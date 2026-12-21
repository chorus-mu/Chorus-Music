use regex::Regex;

pub const IIFE_TAIL: &str = "})(_yt_player);";

pub fn extract_sts(player_js: &str) -> Option<i32> {
    let re = Regex::new(r#"(?:signatureTimestamp|sts)"?\s*[:=]\s*(\d{4,})"#).ok()?;
    re.captures(player_js)?.get(1)?.as_str().parse().ok()
}

pub fn build_injection(player_js: &str, cfg: Option<&super::config::PlayerConfig>) -> String {
    let mut exports = String::from(";");
    if let Some(cfg) = cfg {
        let sig_call = cfg.sig_expr.replace("INPUT", "s");
        exports.push_str(&format!(
            "try{{window._cipherSigFunc=function(s){{\
               try{{return {sig_call};}}catch(e){{return null;}}}};}}catch(e){{}}"
        ));
        let n_class = &cfg.n_class;
        exports.push_str(&format!(
            "try{{window._nTransformFunc=function(n){{try{{\
               var u=new g.{n_class}('https://x.googlevideo.com/videoplayback?n='+n,true);\
               var t=u.get('n');return(t&&t!==n)?t:n;\
             }}catch(e){{return n;}}}};}}catch(e){{}}"
        ));
    }
    exports.push_str(IIFE_TAIL);
    match player_js.rfind(IIFE_TAIL) {
        Some(idx) => {
            let mut out = String::with_capacity(player_js.len() + exports.len());
            out.push_str(&player_js[..idx]);
            out.push_str(&exports);
            out.push_str(&player_js[idx + IIFE_TAIL.len()..]);
            out
        }
        None => format!("{player_js}\n{exports}"),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sts_extracted() {
        assert_eq!(extract_sts("abc signatureTimestamp:20632 def"), Some(20632));
        assert_eq!(extract_sts(r#"...,"sts":19999,..."#), Some(19999));
        assert_eq!(extract_sts("no timestamp here"), None);
    }

    fn cfg() -> super::super::config::PlayerConfig {
        super::super::config::PlayerConfig {
            sts: Some(20670),
            sig_expr: "Ii(25,558,INPUT)".into(),
            n_class: "as".into(),
        }
    }

    #[test]
    fn injection_lands_inside_iife() {
        let js = "var _yt_player={};(function(g){g.foo=1;})(_yt_player);";
        let out = build_injection(js, Some(&cfg()));
        assert!(out.contains("return Ii(25,558,s);"));
        assert!(out.contains("new g.as('https://x.googlevideo.com/videoplayback?n='+n,true)"));
        assert!(!out.contains("INPUT"));
        assert!(out.ends_with(IIFE_TAIL));
        assert!(out.find("window._cipherSigFunc").unwrap() < out.rfind(IIFE_TAIL).unwrap());
    }

    #[test]
    fn injection_skips_unknown_player() {
        let js = "(function(g){})(_yt_player);";
        let out = build_injection(js, None);
        assert!(!out.contains("_cipherSigFunc"));
        assert!(!out.contains("_nTransformFunc"));
        assert!(out.ends_with(IIFE_TAIL));
    }
}
