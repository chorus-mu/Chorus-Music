#[derive(Debug, Clone, PartialEq, Eq)]
pub struct LrcLine {
    pub time_ms: u64,
    pub text: String,
}

pub fn parse_lrc(input: &str) -> Vec<LrcLine> {
    let mut out = Vec::new();
    for raw in input.lines() {
        let trimmed = raw.trim();
        let Some(rest) = trimmed.strip_prefix('[') else {
            continue;
        };
        let Some((stamp, lyric)) = rest.split_once(']') else {
            continue;
        };
        let Some(time_ms) = parse_timestamp_ms(stamp.trim()) else {
            continue;
        };
        out.push(LrcLine {
            time_ms,
            text: lyric.trim().to_owned(),
        });
    }
    out.sort_by_key(|l| l.time_ms);
    out
}

/// Formats metadata and lines into standard `.lrc` text.
pub fn format_lrc(title: &str, artist: &str, lines: &[LrcLine]) -> String {
    let mut sorted = lines.to_vec();
    sorted.sort_by_key(|l| l.time_ms);

    let mut out = String::new();
    if !title.trim().is_empty() {
        out.push_str(&format!("[ti:{}]\n", title.trim()));
    }
    if !artist.trim().is_empty() {
        out.push_str(&format!("[ar:{}]\n", artist.trim()));
    }
    for line in sorted {
        let total_cs = line.time_ms / 10;
        let cs = total_cs % 100;
        let total_secs = total_cs / 100;
        let secs = total_secs % 60;
        let mins = total_secs / 60;
        out.push_str(&format!("[{mins:02}:{secs:02}.{cs:02}] {}\n", line.text));
    }
    out
}

/// Shifts every line timestamp by `delta_ms` (clamped at 0).
pub fn shift_lrc(lines: &mut [LrcLine], delta_ms: i64) {
    for line in lines {
        line.time_ms = (line.time_ms as i64 + delta_ms).max(0) as u64;
    }
}

fn parse_timestamp_ms(stamp: &str) -> Option<u64> {
    let (mins_str, sec_part) = stamp.split_once(':')?;
    let mins: u64 = mins_str.parse().ok()?;
    let (secs_str, frac_str) = match sec_part.split_once('.') {
        Some((s, f)) => (s, f),
        None => (sec_part, "0"),
    };
    let secs: u64 = secs_str.parse().ok()?;
    let ms: u64 = match frac_str.len() {
        0 => 0,
        1 => frac_str.parse::<u64>().ok()? * 100,
        2 => frac_str.parse::<u64>().ok()? * 10,
        _ => frac_str[..3].parse::<u64>().ok()?,
    };
    Some(mins * 60_000 + secs * 1_000 + ms)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_formats_and_shifts_lrc() {
        let sample = "[ti:Midnight Drive]\n[ar:Chorus]\n[00:12.50] First line\n[01:05.125] Second line\n";
        let mut lines = parse_lrc(sample);
        assert_eq!(lines.len(), 2);
        assert_eq!(lines[0].time_ms, 12_500);
        assert_eq!(lines[0].text, "First line");
        assert_eq!(lines[1].time_ms, 65_125);

        shift_lrc(&mut lines, -500);
        assert_eq!(lines[0].time_ms, 12_000);

        let rendered = format_lrc("Midnight Drive", "Chorus", &lines);
        assert!(rendered.contains("[ti:Midnight Drive]"));
        assert!(rendered.contains("[ar:Chorus]"));
        assert!(rendered.contains("[00:12.00] First line"));
        assert!(rendered.contains("[01:04.62] Second line"));
    }
}
