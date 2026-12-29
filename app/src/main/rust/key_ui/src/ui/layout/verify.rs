use crate::draw::Rect;
use super::{content_width, Mode};

#[derive(Clone, Copy, Debug)]
pub struct VerifyLayout {
    pub mode: Mode,
    pub cx: f32,
    pub left: f32,
    pub cw: f32,
    pub caption_y: f32,
    pub ring_cy: f32,
    pub ring_r: f32,
    pub title_y: f32,
    pub detail_y: f32,
    pub card: Rect,
    pub row_h: f32,
    pub footer_y: f32,
    pub show_caption: bool,
    pub show_detail: bool,
    pub show_stage_caption: bool,
}

pub fn verify_layout(w: f32, h: f32) -> VerifyLayout {
    verify_layout_in(w, h, 0.0)
}

/// Layout within the visible Android viewport. A shortened viewport (IME, landscape
/// or split screen) keeps the current step and never pushes the card outside the view.
pub fn verify_layout_in(w: f32, h: f32, top: f32) -> VerifyLayout {
    let cw = content_width(w);
    let left = (w - cw) / 2.0;
    let cx = w / 2.0;
    let mode = if h >= 620.0 && cw >= 256.0 { Mode::Full }
        else if h >= 480.0 && cw >= 236.0 { Mode::Compact } else { Mode::Minimal };
    match mode {
        Mode::Full => full(mode, cx, left, cw, h, top),
        Mode::Compact => compact(mode, cx, left, cw, h, top),
        Mode::Minimal => minimal(mode, cx, left, cw, h, top),
    }
}

fn full(mode: Mode, cx: f32, left: f32, cw: f32, h: f32, top: f32) -> VerifyLayout {
    let top = top + ((h - 554.0) / 2.0).max(16.0);
    let card_y = top + 270.0;
    VerifyLayout { mode, cx, left, cw, caption_y: top + 8.0, ring_cy: top + 110.0,
        ring_r: 65.0, title_y: top + 203.0, detail_y: top + 231.0,
        card: Rect { x: left, y: card_y, w: cw, h: 256.0 }, row_h: 30.0,
        footer_y: card_y + 256.0 + 20.0, show_caption: true,
        show_detail: true, show_stage_caption: true }
}

fn compact(mode: Mode, cx: f32, left: f32, cw: f32, h: f32, top: f32) -> VerifyLayout {
    let top = top + ((h - 456.0) / 2.0).max(10.0);
    let card_y = top + 207.0;
    VerifyLayout { mode, cx, left, cw, caption_y: top + 8.0,
        ring_cy: top + 79.0, ring_r: 46.0, title_y: top + 148.0,
        detail_y: top + 174.0,
        card: Rect { x: left, y: card_y, w: cw, h: 220.0 }, row_h: 25.5,
        footer_y: card_y + 220.0 + 18.0, show_caption: true,
        show_detail: true, show_stage_caption: true }
}

fn minimal(mode: Mode, cx: f32, left: f32, cw: f32, h: f32, top: f32) -> VerifyLayout {
    let show_caption = h >= 176.0;
    let show_detail = h >= 128.0;
    let show_stage_caption = h >= 176.0 && cw >= 128.0;
    // At very short heights keep the current progress and stage title. The
    // decorative heading and secondary sentence are the first things omitted.
    let desired_ring = if h >= 200.0 { 46.0 } else { (h * 0.22).min(40.0) };
    let ring_r = desired_ring.min((cw * 0.38).max(1.0)).max(1.0);
    let caption_room = if show_caption { 25.0 } else { 0.0 };
    let ring_d = 2.0 * ring_r + 8.0;
    let title_room = (h * 0.19).clamp(10.0, 28.0);
    let detail_room = if show_detail { 23.0 } else { 0.0 };
    let group_h = caption_room + ring_d + title_room + detail_room;
    let start = top + ((h - group_h) / 2.0).max(0.0);
    let ring_cy = start + caption_room + ring_r + 4.0;
    let title_y = start + caption_room + ring_d + title_room / 2.0;
    VerifyLayout { mode, cx, left, cw, caption_y: start + 7.0,
        ring_cy, ring_r, title_y, detail_y: title_y + title_room / 2.0 + detail_room / 2.0,
        card: Rect::default(), row_h: 0.0, footer_y: 0.0,
        show_caption, show_detail, show_stage_caption }
}
