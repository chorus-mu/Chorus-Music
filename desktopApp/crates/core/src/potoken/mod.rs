mod botguard;

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

use tokio::sync::Mutex;
use tokio::time::timeout;

use crate::db::{now_secs, Db};
use crate::http::WEB_UA;

const MINT_BUDGET: Duration = Duration::from_secs(60);
const CALL_TIMEOUT: Duration = Duration::from_secs(15);
const EXPIRY_MARGIN: Duration = Duration::from_secs(10 * 60);

struct Minter {
    session_id: String,
    expires_at: Instant,
    inner: botguard::Minter,
    last_used: Instant,
}

impl Minter {
    fn valid_for(&self, session_id: &str) -> bool {
        self.session_id == session_id && Instant::now() < self.expires_at
    }
}

const SESSION_TOKEN_KEY: &str = "potoken_session";

#[derive(serde::Serialize, serde::Deserialize)]
struct SessionToken {
    session_id: String,
    token: String,
    expires_at: i64,
}

impl SessionToken {
    fn valid_for(&self, session_id: &str, now: i64) -> bool {
        self.session_id == session_id && now < self.expires_at
    }
}

pub struct PoTokenGenerator {
    db: Arc<Db>,
    minter: Mutex<Option<Minter>>,
    session_token: Mutex<Option<SessionToken>>,
    runtime_bad: AtomicBool,
}

impl PoTokenGenerator {
    pub fn new(db: Arc<Db>) -> Self {
        let stored: Option<SessionToken> =
            db.get_setting(SESSION_TOKEN_KEY).and_then(|raw| serde_json::from_str(&raw).ok());
        if let Some(t) = &stored {
            tracing::debug!(
                expires_in = t.expires_at - now_secs(),
                "loaded stored PoToken session"
            );
        }
        PoTokenGenerator {
            db,
            minter: Mutex::new(None),
            session_token: Mutex::new(stored),
            runtime_bad: AtomicBool::new(false),
        }
    }

    pub async fn invalidate_session_token(&self) {
        *self.session_token.lock().await = None;
        self.db.delete_setting(SESSION_TOKEN_KEY);
    }

    pub async fn get_session_po_token(&self, visitor_data: &str) -> Option<String> {
        if self.runtime_bad.load(Ordering::SeqCst) {
            return None;
        }
        if let Some(token) = self.cached_session_token(visitor_data).await {
            return Some(token);
        }
        match timeout(MINT_BUDGET, self.mint_session(visitor_data)).await {
            Ok(Ok(token)) => Some(token),
            Ok(Err(e)) => {
                self.on_failure("session", &e).await;
                None
            }
            Err(_) => {
                tracing::warn!("PoToken session mint timed out — degrading");
                self.teardown().await;
                None
            }
        }
    }

    pub async fn get_streaming_po_token(
        &self,
        video_id: &str,
        visitor_data: &str,
    ) -> Option<String> {
        if self.runtime_bad.load(Ordering::SeqCst) {
            return None;
        }
        match timeout(MINT_BUDGET, self.mint_streaming(video_id, visitor_data)).await {
            Ok(Ok(pot)) => Some(pot),
            Ok(Err(e)) => {
                self.on_failure(video_id, &e).await;
                None
            }
            Err(_) => {
                tracing::warn!(video_id, "PoToken streaming mint timed out — degrading");
                self.teardown().await;
                None
            }
        }
    }

    async fn on_failure(&self, what: &str, e: &botguard::Error) {
        tracing::warn!(what, error = %e, "PoToken mint failed — degrading");
        if matches!(e, botguard::Error::Fatal(_)) {
            self.runtime_bad.store(true, Ordering::SeqCst);
        }
        self.teardown().await;
    }

    async fn cached_session_token(&self, visitor_data: &str) -> Option<String> {
        let now = now_secs();
        self.session_token
            .lock()
            .await
            .as_ref()
            .filter(|t| t.valid_for(visitor_data, now))
            .map(|t| t.token.clone())
    }

    /// Ensure `self.minter` holds a valid minter for `visitor_data`, (re)building it (which also
    /// refreshes the cached session token) if needed. Returns the locked guard so callers needing
    /// the minter (streaming mint) can keep using it without a re-lock race.
    async fn ensure_minter<'a>(
        &'a self,
        visitor_data: &str,
    ) -> Result<tokio::sync::MutexGuard<'a, Option<Minter>>, botguard::Error> {
        let mut guard = self.minter.lock().await;
        if !guard.as_ref().is_some_and(|m| m.valid_for(visitor_data)) {
            *guard = Some(self.create_minter(visitor_data).await?);
        }
        Ok(guard)
    }

    async fn mint_session(&self, visitor_data: &str) -> Result<String, botguard::Error> {
        let mut guard = self.ensure_minter(visitor_data).await?;
        if let Some(token) = self.cached_session_token(visitor_data).await {
            return Ok(token);
        }
        let minter = guard.as_mut().expect("minter present");
        minter.last_used = Instant::now();
        let good_for = minter.expires_at.saturating_duration_since(Instant::now());
        let token = timeout(CALL_TIMEOUT, minter.inner.mint(visitor_data))
            .await
            .map_err(|_| botguard::Error::Transient("session mint timed out".into()))??;
        self.store_session_token(visitor_data, token.clone(), good_for).await;
        Ok(token)
    }

    async fn mint_streaming(
        &self,
        video_id: &str,
        visitor_data: &str,
    ) -> Result<String, botguard::Error> {
        let mut guard = self.ensure_minter(visitor_data).await?;
        let minter = guard.as_mut().expect("minter present");
        minter.last_used = Instant::now();
        match timeout(CALL_TIMEOUT, minter.inner.mint(video_id)).await {
            Ok(Ok(pot)) => Ok(pot),
            other => {
                let why = match other {
                    Ok(Err(e)) => e.to_string(),
                    _ => "mint timed out".to_owned(),
                };
                tracing::debug!(error = why, "per-video mint failed, rebuilding minter once");
                let fresh = self.create_minter(visitor_data).await?;
                let pot = timeout(CALL_TIMEOUT, fresh.inner.mint(video_id))
                    .await
                    .map_err(|_| botguard::Error::Transient("mint timed out".into()))??;
                *guard = Some(fresh);
                Ok(pot)
            }
        }
    }

    async fn create_minter(&self, session_id: &str) -> Result<Minter, botguard::Error> {
        let b = botguard::Minter::spawn(WEB_UA.to_owned(), session_id.to_owned()).await?;
        let good_for = Duration::from_secs(b.lifetime_secs).saturating_sub(EXPIRY_MARGIN);

        self.store_session_token(session_id, b.session_token, good_for).await;

        Ok(Minter {
            session_id: session_id.to_owned(),
            expires_at: Instant::now() + good_for,
            inner: b.minter,
            last_used: Instant::now(),
        })
    }

    async fn store_session_token(&self, session_id: &str, token: String, good_for: Duration) {
        let token = SessionToken {
            session_id: session_id.to_owned(),
            token,
            expires_at: now_secs() + good_for.as_secs() as i64,
        };
        if let Ok(json) = serde_json::to_string(&token) {
            self.db.set_setting(SESSION_TOKEN_KEY, &json);
        }
        *self.session_token.lock().await = Some(token);
    }

    pub async fn prewarm(&self, visitor_data: &str) {
        if self.runtime_bad.load(Ordering::SeqCst) {
            return;
        }

        if self.cached_session_token(visitor_data).await.is_some() {
            tracing::info!("PoToken session token still valid — skipping the BotGuard bootstrap");
            return;
        }
        let mut guard = self.minter.lock().await;
        if guard.as_ref().is_some_and(|m| m.valid_for(visitor_data)) {
            return;
        }
        match timeout(MINT_BUDGET, self.create_minter(visitor_data)).await {
            Ok(Ok(m)) => *guard = Some(m),
            Ok(Err(e)) => tracing::warn!(error = %e, "PoToken prewarm failed"),
            Err(_) => tracing::warn!("PoToken prewarm timed out"),
        }
    }

    pub async fn teardown_if_idle(&self, idle: Duration) {
        let mut guard = self.minter.lock().await;
        if guard.as_ref().is_some_and(|m| m.last_used.elapsed() >= idle) {
            *guard = None;
            tracing::debug!("BotGuard runtime torn down (idle)");
        }
    }

    async fn teardown(&self) {
        *self.minter.lock().await = None;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn token(session_id: &str, expires_at: i64) -> SessionToken {
        SessionToken { session_id: session_id.to_owned(), token: "tok".to_owned(), expires_at }
    }

    #[tokio::test]
    async fn a_session_token_can_be_stored_again_after_invalidation() {
        let db = Arc::new(Db::open(std::path::Path::new(":memory:")).unwrap());
        let g = PoTokenGenerator::new(db);

        g.store_session_token("vd123", "tok".to_owned(), Duration::from_secs(3600)).await;
        assert_eq!(g.cached_session_token("vd123").await.as_deref(), Some("tok"));
        assert!(g.db.get_setting(SESSION_TOKEN_KEY).is_some());

        g.invalidate_session_token().await;
        assert_eq!(g.cached_session_token("vd123").await, None);
        assert_eq!(g.db.get_setting(SESSION_TOKEN_KEY), None);

        g.store_session_token("vd123", "tok2".to_owned(), Duration::from_secs(3600)).await;
        assert_eq!(g.cached_session_token("vd123").await.as_deref(), Some("tok2"));
    }

    #[test]
    fn session_token_valid_for_matching_id_and_future_expiry() {
        assert!(token("vd123", 1_000).valid_for("vd123", 900));
    }

    #[test]
    fn session_token_invalid_for_wrong_id() {
        assert!(!token("vd123", 1_000).valid_for("other", 900));
    }

    #[test]
    fn session_token_invalid_when_expired() {
        assert!(!token("vd123", 1_000).valid_for("vd123", 1_000), "expiry is exclusive");
        assert!(!token("vd123", 1_000).valid_for("vd123", 1_001));
    }

    #[test]
    fn session_token_survives_a_round_trip_through_settings() {
        let json = serde_json::to_string(&token("vd123", 4_000)).unwrap();
        let back: SessionToken = serde_json::from_str(&json).unwrap();
        assert!(back.valid_for("vd123", 3_999));
        assert_eq!(back.token, "tok");
        assert!(serde_json::from_str::<SessionToken>("{}").is_err());
        assert!(serde_json::from_str::<SessionToken>("not json").is_err());
    }
}
