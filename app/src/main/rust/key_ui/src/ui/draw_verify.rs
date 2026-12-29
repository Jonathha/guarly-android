//! Composes the verification progress and real stage list within the viewport.
use crate::draw::Frame;
use super::{constants::VERIFY_SHIFT_DP, layout::verify_layout_in, state::Ui, Mode};

/// Conservative single-line fit for the known Portuguese verification strings.
/// This is visual only: Android supplies all stage facts and timing.
pub(super) fn fit_text_size(text: &str, max_width: f32, desired: f32) -> f32 {
    let estimated_units: f32 = text.chars().map(|c| {
        if c.is_whitespace() { 0.35 }
        else if matches!(c, 'm' | 'w' | 'M' | 'W') { 0.84 }
        else if c.is_uppercase() { 0.78 }
        else { 0.62 }
    }).sum();
    desired.min(max_width.max(1.0) / estimated_units.max(1.0))
}

impl Ui {
    pub(super) fn draw_verify(&self, f: &mut Frame, w: f32, h: f32, top: f32, a: f32) {
        let l = verify_layout_in(w, h, top);
        let content_end = if l.mode != Mode::Minimal { l.footer_y + 8.0 }
            else if l.show_detail { l.detail_y + 8.0 } else { l.title_y + 8.0 };
        let dy = ((1.0 - a) * VERIFY_SHIFT_DP).min((top + h - content_end).max(0.0));
        let finished = self.step >= super::STEP_COUNT as i32;
        self.draw_verify_progress(f, &l, dy, a, finished);
        if l.mode != Mode::Minimal { self.draw_verify_steps(f, &l, dy, a, finished); }
    }
}
