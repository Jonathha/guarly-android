//! Renders actual stage progress, with the Guarly diagnostic palette.
use crate::draw::*;
use super::{math::ease_out, state::Ui, layout::VerifyLayout, draw_verify::fit_text_size,
    STEP_COUNT, STEP_TITLES, STEP_DETAILS, Mode};

impl Ui {
    pub(super) fn draw_verify_progress(&self, f: &mut Frame, l: &VerifyLayout, dy: f32, a: f32, finished: bool) {
        let t = self.theme.verification();
        let step_idx = self.step.clamp(0, STEP_COUNT as i32 - 1) as usize;
        let max_text = l.cw - 12.0;
        if l.show_caption {
            let caption = "VERIFICAÇÃO DE SEGURANÇA";
            f.text(caption, l.cx, l.caption_y + dy, fit_text_size(caption, max_text, 12.0),
                WEIGHT_MEDIUM, ALIGN_CENTER, 0.06, with_alpha(t.muted, a));
        }
        let stroke = if l.mode == Mode::Full { 8.0 } else { (l.ring_r * 0.14).clamp(1.5, 6.0) };
        let cy = l.ring_cy + dy;
        f.fill_circle(l.cx, cy, (l.ring_r - stroke).max(1.0), with_alpha(t.container, a));
        f.stroke_circle(l.cx, cy, l.ring_r, stroke, with_alpha(t.primary, 0.18 * a));
        if !finished {
            let seg = 360.0 / STEP_COUNT as f32;
            let start = -90.0 + seg * self.step as f32;
            let pulse = 0.24 + 0.12 * (self.clock * 3.2).sin();
            // Only the current stage has a low-alpha pulse. The opaque arc
            // exclusively represents the progress reported by the activation.
            f.stroke_arc(l.cx, cy, l.ring_r, start, seg, stroke, with_alpha(t.primary, pulse * a));
        }
        let sweep = 360.0 * (self.shown_pct / 100.0).clamp(0.0, 1.0);
        if sweep >= 359.5 { f.stroke_circle(l.cx, cy, l.ring_r, stroke, with_alpha(t.primary, a)); }
        else { f.stroke_arc(l.cx, cy, l.ring_r, -90.0, sweep, stroke, with_alpha(t.primary, a)); }
        let pct = format!("{}%", self.shown_pct.round() as i32);
        let pct_size = fit_text_size(&pct, 2.0 * (l.ring_r - stroke).max(1.0),
            if l.mode == Mode::Full { 34.0 } else { (l.ring_r * 0.60).min(28.0) });
        let pct_y = if l.show_stage_caption { cy - 7.0 } else { cy };
        f.text(&pct, l.cx, pct_y, pct_size, WEIGHT_SEMIBOLD, ALIGN_CENTER, 0.0, with_alpha(t.on_background, a));
        if l.show_stage_caption {
            let stage = if finished { format!("{}/{}", STEP_COUNT, STEP_COUNT) }
                else { format!("{}/{}", step_idx + 1, STEP_COUNT) };
            f.text(&stage, l.cx, cy + 14.0, 11.0, WEIGHT_MEDIUM, ALIGN_CENTER, 0.0,
                with_alpha(t.muted, a));
        }
        let (title, detail) = if finished { ("Tudo pronto", "Licença verificada") }
            else { (STEP_TITLES[step_idx], STEP_DETAILS[step_idx]) };
        let swap = ease_out(self.swap_t);
        // Keep the new stage legible from its first frame while easing in place.
        let sa = a * (0.90 + 0.10 * swap);
        let sy = (1.0 - swap) * 3.0;
        let title_size = fit_text_size(title, max_text,
            if l.mode == Mode::Full { 21.0 } else if l.ring_r < 22.0 { 11.0 } else { 18.0 });
        f.text(title, l.cx, l.title_y + dy + sy, title_size, WEIGHT_SEMIBOLD, ALIGN_CENTER, 0.0, with_alpha(t.on_background, sa));
        if l.show_detail && !detail.is_empty() {
            let size = fit_text_size(detail, max_text, 14.0);
            f.text(detail, l.cx, l.detail_y + dy, size, WEIGHT_REGULAR, ALIGN_CENTER, 0.0, with_alpha(t.muted, sa));
        }
    }
}
