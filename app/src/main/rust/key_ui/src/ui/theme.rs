use crate::draw::{argb, Color};

#[derive(Clone, Copy, Debug)]
pub struct Theme {
    pub background: Color,
    pub on_background: Color,
    pub muted: Color,
    pub primary: Color,
    pub on_primary: Color,
    pub error: Color,
    pub outline: Color,
    pub container: Color,
}

impl Theme {
    pub const LEN: usize = 8;

    /// Guarly diagnostic palette for the verification scene only. Keep the
    /// activation form's background and theme intact during the crossfade.
    pub(super) fn verification(self) -> Theme {
        let luminance = (299 * ((self.background >> 16) & 255)
            + 587 * ((self.background >> 8) & 255)
            + 114 * (self.background & 255)) / 1000;
        let dark = luminance < 128;
        Theme {
            on_background: if dark { 0xffe6f6ff } else { 0xff0b1a2b },
            muted: if dark { 0xffc9d6e0 } else { 0xff34495c },
            primary: if dark { 0xff7fd8ff } else { 0xff096f9d },
            on_primary: if dark { 0xff04121f } else { 0xffffffff },
            outline: if dark { 0xffe6f6ff } else { 0xff0b1a2b },
            container: if dark { 0xff101a24 } else { 0xffeef7fd },
            ..self
        }
    }

    pub fn from_slice(c: &[i32]) -> Option<Theme> {
        if c.len() < Self::LEN {
            return None;
        }
        let u = |i: usize| c[i] as u32;
        Some(Theme {
            background: u(0),
            on_background: u(1),
            muted: u(2),
            primary: u(3),
            on_primary: u(4),
            error: u(5),
            outline: u(6),
            container: u(7),
        })
    }
}

impl Default for Theme {
    fn default() -> Self {
        Theme {
            background: argb(255, 16, 18, 20),
            on_background: argb(255, 230, 232, 235),
            muted: argb(255, 160, 166, 174),
            primary: argb(255, 120, 170, 255),
            on_primary: argb(255, 10, 30, 70),
            error: argb(255, 255, 120, 110),
            outline: argb(255, 120, 126, 134),
            container: argb(255, 28, 31, 35),
        }
    }
}
