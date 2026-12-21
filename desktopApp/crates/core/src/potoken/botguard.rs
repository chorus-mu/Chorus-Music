use std::sync::OnceLock;
use std::thread;

use tokio::sync::{mpsc, oneshot};

use base64::Engine;
use rustypipe_botguard::{Botguard, Error as BgError};

const POT_OVERHEAD: usize = 14;
const ACCEPTED_MAX_IT: usize = 64;
const MAX_BOOTSTRAPS: usize = 8;
const CLASS_PROBE: &str = "chorusprobe";

#[derive(Debug, thiserror::Error)]
pub enum Error {
    #[error("botguard runtime: {0}")]
    Fatal(String),
    #[error("botguard: {0}")]
    Transient(String),
}

fn classify(e: BgError) -> Error {
    Error::Transient(e.to_string())
}

enum Cmd {
    Bootstrap {
        user_agent: String,
        session_ident: String,
        reply: oneshot::Sender<Result<(u64, String, u64), Error>>,
    },
    Mint {
        generation: u64,
        ident: String,
        reply: oneshot::Sender<Result<String, Error>>,
    },
    Shutdown {
        generation: u64,
    },
}

fn host() -> &'static mpsc::UnboundedSender<Cmd> {
    static HOST: OnceLock<mpsc::UnboundedSender<Cmd>> = OnceLock::new();
    HOST.get_or_init(|| {
        let (tx, mut rx) = mpsc::unbounded_channel::<Cmd>();
        let _ = thread::Builder::new().name("botguard".into()).spawn(move || {
            let Ok(rt) = tokio::runtime::Builder::new_current_thread().enable_all().build() else {
                return;
            };
            rt.block_on(async move {
                let mut generation = 0_u64;
                let mut live: Option<(u64, Botguard)> = None;
                while let Some(cmd) = rx.recv().await {
                    match cmd {
                        Cmd::Bootstrap { user_agent, session_ident, reply } => {
                            drop(live.take());
                            generation += 1;
                            match bootstrap(&user_agent, &session_ident).await {
                                Ok((bg, token, lifetime)) => {
                                    if reply.send(Ok((generation, token, lifetime))).is_ok() {
                                        live = Some((generation, bg));
                                    }
                                }
                                Err(e) => {
                                    let _ = reply.send(Err(e));
                                }
                            }
                        }
                        Cmd::Mint { generation: g, ident, reply } => {
                            let minted = match &mut live {
                                Some((live_gen, bg)) if *live_gen == g => {
                                    bg.mint_token(&ident).await.map_err(classify)
                                }
                                _ => Err(Error::Transient("botguard runtime is gone".into())),
                            };
                            let _ = reply.send(minted);
                        }
                        Cmd::Shutdown { generation: g } => {
                            if live.as_ref().is_some_and(|(live_gen, _)| *live_gen == g) {
                                live = None;
                            }
                        }
                    }
                }
            });
        });
        tx
    })
}

pub struct Minter {
    generation: u64,
}

impl Drop for Minter {
    fn drop(&mut self) {
        let _ = host().send(Cmd::Shutdown { generation: self.generation });
    }
}

pub struct Bootstrap {
    pub minter: Minter,
    pub session_token: String,
    pub lifetime_secs: u64,
}

impl Minter {
    pub async fn spawn(user_agent: String, session_ident: String) -> Result<Bootstrap, Error> {
        let (reply, rx) = oneshot::channel();
        host()
            .send(Cmd::Bootstrap { user_agent, session_ident, reply })
            .map_err(|_| Error::Fatal("botguard thread unavailable".into()))?;
        let (generation, session_token, lifetime_secs) = rx
            .await
            .map_err(|_| Error::Fatal("botguard thread stopped during bootstrap".into()))??;
        Ok(Bootstrap { minter: Minter { generation }, session_token, lifetime_secs })
    }

    pub async fn mint(&self, ident: &str) -> Result<String, Error> {
        let (reply, rx) = oneshot::channel();
        host()
            .send(Cmd::Mint { generation: self.generation, ident: ident.to_owned(), reply })
            .map_err(|_| Error::Transient("botguard thread gone".into()))?;
        rx.await.map_err(|_| Error::Transient("botguard thread gone".into()))?
    }
}

async fn bootstrap(
    user_agent: &str,
    session_ident: &str,
) -> Result<(Botguard, String, u64), Error> {
    let mut last = None;
    for attempt in 1..=MAX_BOOTSTRAPS {
        drop(last.take());
        let mut bg = Botguard::builder().user_agent(user_agent).init().await.map_err(classify)?;
        let token = bg.mint_token(session_ident).await.map_err(classify)?;
        let it =
            integrity_token_len(&bg.mint_token(CLASS_PROBE).await.map_err(classify)?, CLASS_PROBE);
        let lifetime = u64::from(bg.lifetime());
        if it.is_some_and(|n| n <= ACCEPTED_MAX_IT) {
            tracing::info!(
                attempt,
                it_bytes = it,
                ttl = lifetime,
                "PoToken minter ready (accepted integrity-token class)"
            );
            return Ok((bg, token, lifetime));
        }
        tracing::debug!(
            attempt,
            it_bytes = it,
            "botguard bootstrap in the rejected class, re-rolling"
        );
        last = Some((bg, token, lifetime, it));
    }
    let (bg, token, lifetime, it) = last.expect("MAX_BOOTSTRAPS >= 1");
    tracing::warn!(
        it_bytes = it,
        ttl = lifetime,
        "no accepted-class integrity token in {MAX_BOOTSTRAPS} bootstraps, using a rejected-class \
         token (expect 403s; if this keeps happening the class arithmetic has drifted)"
    );
    Ok((bg, token, lifetime))
}

fn integrity_token_len(pot: &str, ident: &str) -> Option<usize> {
    // `mint_token` returns padded base64url; the harness scripts print it unpadded. Take either.
    let bytes =
        base64::engine::general_purpose::URL_SAFE_NO_PAD.decode(pot.trim_end_matches('=')).ok()?;
    let ident_len = urlencoding::decode(ident).map_or(ident.len(), |d| d.len());
    bytes.len().checked_sub(ident_len + POT_OVERHEAD)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn integrity_token_len_recovers_the_class() {
        let accepted = "MlXqPDpAlDMkCOoCacp97o6hlNiTzyEqbbG19_M6xd4CsWjs_-As_87AhhsJc8P0TBrOBz-NyIZOkBW27jzq9IdgG3iWL8UIP2Z1mH_re9kA4X-E0VNg";
        let rejected = "MlnHbcTsx94ZOMcvkb-5qM8WsZx58c29FKoGcMaRe-7qyQbSAGmxZKrMAr-_WcwQ3Ayn6QcZJUyQwkDM71r6lMts9NLt3mH9kVN6Ni7xo7et0t-naMX8Jore2A";
        assert_eq!(integrity_token_len(accepted, "PtHEr7siapo"), Some(62));
        assert_eq!(integrity_token_len(rejected, "PtHEr7siapo"), Some(66));
        assert!(integrity_token_len(accepted, "PtHEr7siapo").is_some_and(|n| n <= ACCEPTED_MAX_IT));
        assert!(!integrity_token_len(rejected, "PtHEr7siapo").is_some_and(|n| n <= ACCEPTED_MAX_IT));
        let accepted = "MldAxqY0sPmld0CGvy1qox-s0QDoTXL3AJxdjPbq4pBS89h7h4WOHpy1fuY5Zz8HPfFLGHe-ixzcpqQE_VVUZI_zB5WChS3SEWfX2XX75JvoXRs3CVaQAGg=";
        let rejected = "MlvyqrBNLadFw_LuU-t15y1qI2R2voSyIh5klPfZ2-HJ0cqb9PFteuTvWuZrV9Lrm2xy9fuY4DHk1PS4KMyL9RqGDRXH6_NulJN3UlFbyBCCHL7QCQzKbGshvqFF";
        assert_eq!(integrity_token_len(accepted, "GFBgHNvwfpQ"), Some(64));
        assert_eq!(integrity_token_len(rejected, "GFBgHNvwfpQ"), Some(68));
        assert!(integrity_token_len(accepted, "GFBgHNvwfpQ").is_some_and(|n| n <= ACCEPTED_MAX_IT));
        assert!(!integrity_token_len(rejected, "GFBgHNvwfpQ").is_some_and(|n| n <= ACCEPTED_MAX_IT));
    }

    #[test]
    fn js_errors_are_transient() {
        assert!(matches!(classify(BgError::Js("boom".into())), Error::Transient(_)));
        assert!(matches!(classify(BgError::InvalidPoToken("nope".into())), Error::Transient(_)));
    }

    #[test]
    fn integrity_token_len_rejects_garbage() {
        assert_eq!(integrity_token_len("not base64!!", "PtHEr7siapo"), None);
        assert_eq!(integrity_token_len("MlU=", "PtHEr7siapo"), None, "shorter than the overhead");
    }

    #[test]
    fn integrity_token_len_uses_the_decoded_identifier() {
        assert_eq!(
            integrity_token_len("MlXqPDpAlDMkCOoCacp97o6hlNiTzyEqbbG19_M6xd4CsWjs_-As_87AhhsJc8P0TBrOBz-NyIZOkBW27jzq9IdgG3iWL8UIP2Z1mH_re9kA4X-E0VNg", "abcdefgh%3D"),
            Some(64),
            "%3D is one byte, not three"
        );
    }
}

#[cfg(test)]
mod live {
    use super::*;
    use std::time::Instant;

    #[tokio::test]
    #[ignore = "hits live YouTube"]
    async fn botguard_mints_an_accepted_token() {
        let visitor = std::env::var("CHORUS_VISITOR_DATA")
            .expect("set CHORUS_VISITOR_DATA to the app's visitor_data setting");
        let video_id = std::env::var("CHORUS_VIDEO_ID").unwrap_or_else(|_| "PtHEr7siapo".into());

        let t0 = Instant::now();
        let b = Minter::spawn(crate::http::WEB_UA.to_owned(), visitor.clone())
            .await
            .expect("bootstrap");
        let boot = t0.elapsed();
        let t1 = Instant::now();
        let pot = b.minter.mint(&video_id).await.expect("mint");
        let it = integrity_token_len(&pot, &video_id);
        println!(
            "bootstrap {boot:?} (ttl {}s) | mint {:?} it {it:?}\npot {pot}",
            b.lifetime_secs,
            t1.elapsed()
        );
        assert!(it.is_some_and(|n| n <= ACCEPTED_MAX_IT), "mint fell out of the accepted class");
        drop(b);
        let again = Minter::spawn(crate::http::WEB_UA.to_owned(), visitor)
            .await
            .expect("second bootstrap after teardown");
        let pot2 = again.minter.mint(&video_id).await.expect("mint after teardown");
        println!("after teardown: it {:?}", integrity_token_len(&pot2, &video_id));
        assert!(integrity_token_len(&pot2, &video_id).is_some_and(|n| n <= ACCEPTED_MAX_IT));
    }

    #[tokio::test]
    #[ignore = "hits live YouTube"]
    async fn session_token_is_reminted_after_invalidation() {
        let visitor = std::env::var("CHORUS_VISITOR_DATA")
            .expect("set CHORUS_VISITOR_DATA to the app's visitor_data setting");
        let db =
            std::sync::Arc::new(crate::db::Db::open(std::path::Path::new(":memory:")).unwrap());
        let g = crate::potoken::PoTokenGenerator::new(db);

        assert!(g.get_session_po_token(&visitor).await.is_some(), "first mint");
        g.invalidate_session_token().await;
        let t1 = Instant::now();
        assert!(
            g.get_session_po_token(&visitor).await.is_some(),
            "no session token after invalidation: the minter is alive but nothing re-mints"
        );

        println!("re-mint after invalidation: {:?}", t1.elapsed());
    }
}
