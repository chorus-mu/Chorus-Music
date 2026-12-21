#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum PauseReason {
    #[default]
    None,
    AudioFocusLost,
    SystemSuspend,
    DeviceDisconnected,
    Muted,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct AutoPauseState {
    reason: PauseReason,
    should_resume: bool,
}

impl AutoPauseState {
    pub fn is_paused_by_system(&self) -> bool {
        self.reason != PauseReason::None
    }

    pub fn active_reason(&self) -> PauseReason {
        self.reason
    }

    /// Records an external interruption. Returns `true` if playback should pause now.
    pub fn interrupt(&mut self, reason: PauseReason, was_playing: bool) -> bool {
        if reason == PauseReason::None {
            return false;
        }
        if self.reason == PauseReason::None {
            self.should_resume = was_playing;
        } else if was_playing {
            self.should_resume = true;
        }
        self.reason = reason;
        was_playing
    }

    /// Clears a matching interruption. Returns `true` if playback should automatically resume.
    pub fn clear(&mut self, reason: PauseReason) -> bool {
        if self.reason != reason {
            return false;
        }
        self.reason = PauseReason::None;
        let resume = self.should_resume;
        self.should_resume = false;
        resume
    }

    /// Forgets any pending auto-resume (for example when the user manually hits Pause).
    pub fn cancel_resume(&mut self) {
        self.should_resume = false;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn interrupts_and_resumes_only_when_previously_playing() {
        let mut ap = AutoPauseState::default();
        assert!(!ap.is_paused_by_system());

        assert!(ap.interrupt(PauseReason::AudioFocusLost, true));
        assert!(ap.is_paused_by_system());
        // Clearing a different reason does nothing.
        assert!(!ap.clear(PauseReason::Muted));
        assert!(ap.clear(PauseReason::AudioFocusLost));
        assert!(!ap.is_paused_by_system());

        // If user was paused, interrupting doesn't trigger resume on clear.
        assert!(!ap.interrupt(PauseReason::SystemSuspend, false));
        assert!(!ap.clear(PauseReason::SystemSuspend));

        // Manual pause cancels pending resume.
        assert!(ap.interrupt(PauseReason::DeviceDisconnected, true));
        ap.cancel_resume();
        assert!(!ap.clear(PauseReason::DeviceDisconnected));
    }
}
