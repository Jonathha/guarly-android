use crate::draw::*;
use super::{helpers::spinner, math::ease_out, state::Ui, layout::VerifyLayout,
    draw_verify::fit_text_size, STEP_COUNT, STEP_TITLES};

impl Ui {
    pub(super) fn draw_verify_steps(&self, f: &mut Frame, l: &VerifyLayout, dy: f32, a: f32, finished: bool) {
        let t = self.theme.verification();
        let card = Rect { y: l.card.y + dy, ..l.card };
        f.fill_round_rect(card, 22.0, with_alpha(t.container, a));
        f.stroke_round_rect(card, 22.0, 1.0, with_alpha(t.outline, 0.16 * a));
        for i in 0..STEP_COUNT {
            let row_y = l.card.y + 8.0 + i as f32 * l.row_h + dy;
            let cy = row_y + l.row_h / 2.0;
            let active = !finished && i as i32 == self.step;
            if active {
                let active_row = Rect { x: l.card.x + 8.0, y: row_y + 2.0,
                    w: l.card.w - 16.0, h: l.row_h - 4.0 };
                f.fill_round_rect(active_row, 12.0, with_alpha(t.primary, 0.11 * a));
                f.stroke_round_rect(active_row, 12.0, 1.0, with_alpha(t.primary, 0.32 * a));
                f.fill_round_rect(Rect { x: active_row.x + 4.0, y: cy - 9.0, w: 3.0, h: 18.0 },
                    1.5, with_alpha(t.primary, a));
            }
            let icx = l.card.x + 27.0;
            let done = ease_out(self.done_t[i]);
            if done < 0.999 && !active {
                f.stroke_circle(icx, cy, 10.25, 1.25, with_alpha(t.on_background, 0.34 * (1.0 - done) * a));
                f.text(&(i + 1).to_string(), icx, cy, 10.0, WEIGHT_MEDIUM, ALIGN_CENTER,
                    0.0, with_alpha(t.muted, (1.0 - done) * a));
            }
            if done > 0.001 {
                f.fill_circle(icx, cy, 11.0 * done, with_alpha(t.primary, a));
                let c = with_alpha(t.on_primary, a * done);
                f.line(icx - 4.5, cy + 0.5, icx - 1.5, cy + 3.5, 2.0, c);
                f.line(icx - 1.5, cy + 3.5, icx + 4.5, cy - 3.5, 2.0, c);
            }
            if active { spinner(f, icx, cy, 10.0, 2.0, self.clock, with_alpha(t.primary, a),
                with_alpha(t.on_background, 0.12 * a)); }
            let color = if active || (i as i32) < self.step { t.on_background } else { t.muted };
            let weight = if active { WEIGHT_SEMIBOLD } else { WEIGHT_REGULAR };
            let size = fit_text_size(STEP_TITLES[i], l.card.w - 76.0, 15.0);
            f.text(STEP_TITLES[i], l.card.x + 56.0, cy, size, weight, ALIGN_LEFT,
                0.0, with_alpha(color, a));
        }
        if !finished {
            let footer = "Mantenha o aplicativo aberto.";
            f.text(footer, l.cx, l.footer_y + dy, fit_text_size(footer, l.cw - 12.0, 12.0),
                WEIGHT_REGULAR, ALIGN_CENTER, 0.0, with_alpha(t.muted, a));
        }
    }
}
