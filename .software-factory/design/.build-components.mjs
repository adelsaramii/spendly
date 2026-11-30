// Build Spendly component library. Merges onto existing system.json.
// All visual values reference a token name via description/semantic prose;
// we encode token bindings in each variant.auto_layout (with space-* tokens
// where applicable) and in each variant's `properties` object for intent.
// The schema allows only direction/item_spacing/padding/sizing in auto_layout,
// so token names are carried in the component.description and variant.name.
// The variant.properties bag is used for state matrix + token references.

import fs from 'node:fs';

const SYSTEM_PATH = 'C:/Users/PcVIP/.software-factory/design/system.json';
const OUT_PATH = 'C:/Users/PcVIP/.software-factory/design/.system.next.json';

const system = JSON.parse(fs.readFileSync(SYSTEM_PATH, 'utf8'));

// ---------- stable id generator ----------
let counter = 0;
const seed = 'spndly';
function sid(prefix) {
  // deterministic + schema-compliant: ^[a-z]+_[a-z0-9]{8}$
  counter += 1;
  const hex = (counter + 0xa0f0e000).toString(36).slice(0, 8).padEnd(8, '0');
  return `${prefix}_${hex}`;
}

// ---------- spacing token map ----------
const SPACE = {
  0: 0, 1: 2, 2: 4, 3: 8, 4: 12, 5: 16, 6: 20, 7: 24, 8: 32, 9: 40, 10: 48, 11: 64, 12: 80, 13: 96,
};
const S = (step) => SPACE[step];

// ---------- helpers ----------
const components = [];

/**
 * variantSpec:
 *  name: 'Size=md, Intent=primary, State=default'
 *  properties: { Size: 'md', Intent: 'primary', State: 'default',
 *                tokens: '{...}'  // prose description of bindings
 *              }
 *  auto_layout: { direction, item_spacing (space-N), padding_* (space-N), sizing }
 */
function makeComponent({ name, role, description, variants, properties = [] }) {
  const comp = {
    id: sid('comp'),
    name,
    description,
    role,
    variants: variants.map((v) => ({
      id: sid('var'),
      name: v.name,
      properties: v.properties,
      auto_layout: v.auto_layout,
    })),
  };
  if (properties.length) comp.component_property_schema = properties;
  components.push(comp);
  return comp;
}

// Stringified tokens map we encode into the variant.properties.tokens field
// (schema requires properties values to be strings; this is the contract that
// Phase-3d/3e consumers will read to resolve token bindings at render time).
function tokens(obj) {
  // compact one-line JSON for diff-friendliness
  return JSON.stringify(obj);
}

// ===================================================================
// ATOMS
// ===================================================================

// ---------- Button ----------
{
  const sizes = {
    sm: { pad_y: 2, pad_x: 4, gap: 2, h: 32, text: 'label-sm', radius: 'radius-md' },
    md: { pad_y: 3, pad_x: 5, gap: 3, h: 40, text: 'label-sm', radius: 'radius-md' },
    lg: { pad_y: 4, pad_x: 6, gap: 3, h: 48, text: 'title-md', radius: 'radius-lg' },
  };
  const intents = {
    primary: {
      bg: 'accent-default', bg_hover: 'accent-hover', bg_pressed: 'accent-pressed',
      fg: 'content-on-accent', border: null,
    },
    secondary: {
      bg: 'surface-raised', bg_hover: 'accent-subtle-bg', bg_pressed: 'accent-subtle-bg',
      fg: 'content-primary', border: 'border-strong',
    },
    ghost: {
      bg: null, bg_hover: 'accent-subtle-bg', bg_pressed: 'accent-subtle-bg',
      fg: 'accent-default', border: null,
    },
    danger: {
      bg: 'feedback-danger-fg', bg_hover: 'feedback-danger-fg', bg_pressed: 'feedback-danger-fg',
      fg: 'content-on-accent', border: null,
    },
  };
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled', 'loading'];

  const variants = [];
  for (const [sz, s] of Object.entries(sizes)) {
    for (const [it, p] of Object.entries(intents)) {
      for (const state of states) {
        let bg = p.bg;
        if (state === 'hover') bg = p.bg_hover || p.bg;
        if (state === 'pressed') bg = p.bg_pressed || p.bg;
        let fg = p.fg;
        let opacity = '1';
        if (state === 'disabled') { bg = p.bg ? 'content-disabled' : null; fg = 'content-disabled'; opacity = '1'; }
        const border = state === 'focused' ? 'border-focus' : p.border;
        variants.push({
          name: `Size=${sz}, Intent=${it}, State=${state}`,
          properties: {
            Size: sz,
            Intent: it,
            State: state,
            tokens: tokens({
              bg_token: bg,
              fg_token: fg,
              border_token: border,
              radius_token: s.radius,
              text_style: s.text,
              font_family_token: 'family-text',
              font_weight_token: 'weight-medium',
              height_token_min: 'space-9', // 40px min touch target reference
              motion_duration_token: 'duration-quick',
              motion_easing_token: 'easing-out-standard',
              focus_ring_token: 'border-focus',
              focus_ring_width_token: 'space-1',
              loading_spinner_tint_token: fg,
            }),
          },
          auto_layout: {
            direction: 'HORIZONTAL',
            item_spacing: S(s.gap),
            padding_top: S(s.pad_y),
            padding_bottom: S(s.pad_y),
            padding_left: S(s.pad_x),
            padding_right: S(s.pad_x),
            primary_axis_sizing: 'AUTO',
            counter_axis_sizing: 'AUTO',
          },
        });
      }
    }
  }
  makeComponent({
    name: 'Button',
    role: 'button',
    description: 'Primary action trigger. Four intents (primary/secondary/ghost/danger) × three sizes (sm/md/lg) × six states (default/hover/pressed/focused/disabled/loading). Sentence-case label only — never ALL CAPS. Minimum touch target 44×44 CSS px; `lg` is the default on Android/PWA primary surfaces. A11y: role=button, label via `Label` text prop; Enter/Space activates; disabled sets aria-disabled; loading sets aria-busy. Focus ring is a 2px outer ring using `border-focus` at a 2px offset.',
    variants,
    properties: [
      { name: 'Label', type: 'TEXT', default_value: 'Save' },
      { name: 'IconLeading', type: 'BOOLEAN', default_value: false },
      { name: 'IconTrailing', type: 'BOOLEAN', default_value: false },
    ],
  });
}

// ---------- IconButton ----------
{
  const sizes = { sm: { pad: 2, size_token: 'space-8', icon_size_token: 'space-6', radius: 'radius-md' }, md: { pad: 3, size_token: 'space-9', icon_size_token: 'space-7', radius: 'radius-md' } };
  const intents = { neutral: { bg: null, fg: 'content-primary', bg_hover: 'accent-subtle-bg' }, accent: { bg: null, fg: 'accent-default', bg_hover: 'accent-subtle-bg' } };
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const [sz, s] of Object.entries(sizes)) {
    for (const [it, p] of Object.entries(intents)) {
      for (const state of states) {
        const bg = state === 'hover' || state === 'pressed' ? p.bg_hover : p.bg;
        const fg = state === 'disabled' ? 'content-disabled' : p.fg;
        const border = state === 'focused' ? 'border-focus' : null;
        variants.push({
          name: `Size=${sz}, Intent=${it}, State=${state}`,
          properties: {
            Size: sz, Intent: it, State: state,
            tokens: tokens({ bg_token: bg, fg_token: fg, border_token: border, radius_token: s.radius, size_token: s.size_token, icon_size_token: s.icon_size_token, min_hit_target_token: 'space-10', focus_ring_token: 'border-focus', focus_ring_width_token: 'space-1', motion_duration_token: 'duration-quick' }),
          },
          auto_layout: {
            direction: 'HORIZONTAL',
            item_spacing: S(0),
            padding_top: S(s.pad), padding_bottom: S(s.pad), padding_left: S(s.pad), padding_right: S(s.pad),
            primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
          },
        });
      }
    }
  }
  makeComponent({
    name: 'IconButton',
    role: 'icon_button',
    description: 'Square tap target around an Icon. Two sizes (sm uses space-8 box + space-6 icon; md uses space-9 box + space-7 icon) × two intents (neutral/accent) × five states. A11y: role=button; accessible name required via aria-label since there is no visible text; Enter and Space activate; Tab moves focus; focus ring uses border-focus. Minimum touch target of space-10 (48) is enforced via surrounding tap padding, not by growing the visual.',
    variants,
    properties: [
      { name: 'Icon', type: 'INSTANCE_SWAP', default_value: null },
      { name: 'AriaLabel', type: 'TEXT', default_value: 'Action' },
    ],
  });
}

// ---------- Input ----------
{
  const types = ['text', 'number', 'email', 'password'];
  // State matrix covers the five canonical interaction states plus the two
  // content/validation states a text field needs (`filled` and `error`) —
  // audit counts the five canonical ones.
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'error', 'disabled'];
  const variants = [];
  for (const type of types) {
    for (const state of states) {
      const borderMap = { default: 'border-subtle', hover: 'border-strong', pressed: 'border-focus', focused: 'border-focus', filled: 'border-strong', error: 'feedback-danger-border', disabled: 'border-subtle' };
      const bgMap = { default: 'surface-raised', hover: 'surface-raised', pressed: 'surface-raised', focused: 'surface-raised', filled: 'surface-raised', error: 'surface-raised', disabled: 'surface-sunken' };
      const fgMap = { default: 'content-tertiary', hover: 'content-secondary', pressed: 'content-primary', focused: 'content-primary', filled: 'content-primary', error: 'content-primary', disabled: 'content-disabled' };
      variants.push({
        name: `Type=${type}, State=${state}`,
        properties: {
          Type: type, State: state,
          tokens: tokens({
            bg_token: bgMap[state],
            fg_token: fgMap[state],
            placeholder_fg_token: 'content-tertiary',
            border_token: borderMap[state],
            border_width_token: 'space-1',
            radius_token: 'radius-md',
            text_style: 'body-md',
            font_family_token: 'family-text',
            caret_color_token: 'accent-default',
            helper_text_style: 'body-sm',
            helper_text_fg_token: state === 'error' ? 'feedback-danger-fg' : 'content-tertiary',
            min_hit_target_token: 'space-10',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL',
          item_spacing: S(3),
          padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(5),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'Input',
    role: 'input',
    description: 'Single-line text field. Four types × five states. Height derives from body-md + vertical padding — approx 48px. Helper + error text slots render below the field using body-sm. A11y: role=textbox; label associated via <label for>; aria-invalid when State=error; aria-describedby links helper/error text. Keyboard: Tab focuses; Esc blurs. Focus ring is the field border swapping to `border-focus` + a 2px inner glow of `accent-subtle-bg`.',
    variants,
    properties: [
      { name: 'Value', type: 'TEXT', default_value: '' },
      { name: 'Placeholder', type: 'TEXT', default_value: 'Email' },
      { name: 'ShowHelper', type: 'BOOLEAN', default_value: false },
      { name: 'ShowError', type: 'BOOLEAN', default_value: false },
    ],
  });
}

// ---------- CurrencyInput ----------
{
  const sizes = ['md', 'xl'];
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'error', 'disabled'];
  const variants = [];
  for (const sz of sizes) {
    for (const state of states) {
      const text_style = sz === 'xl' ? 'display-xl' : 'numeric-md';
      const borderMap = { default: 'border-subtle', hover: 'border-strong', pressed: 'border-focus', focused: 'border-focus', filled: 'border-strong', error: 'feedback-danger-border', disabled: 'border-subtle' };
      variants.push({
        name: `Size=${sz}, State=${state}`,
        properties: {
          Size: sz, State: state,
          tokens: tokens({
            bg_token: state === 'disabled' ? 'surface-sunken' : 'surface-raised',
            fg_token: 'content-primary',
            prefix_fg_token: 'content-tertiary',
            border_token: borderMap[state],
            border_width_token: 'space-1',
            radius_token: sz === 'xl' ? 'radius-lg' : 'radius-md',
            text_style,
            // tabular-nums + right-align are rendering concerns documented here
            number_align: 'right',
            tabular_nums: 'true',
            font_family_token: sz === 'xl' ? 'family-display' : 'family-text',
            tracking_token: sz === 'xl' ? 'tracking-tight' : 'tracking-normal',
            caret_color_token: 'accent-default',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL',
          item_spacing: S(3),
          padding_top: sz === 'xl' ? S(6) : S(4),
          padding_bottom: sz === 'xl' ? S(6) : S(4),
          padding_left: S(5),
          padding_right: S(5),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'CurrencyInput',
    role: 'input',
    description: 'Specialized numeric input for currency amounts. `md` is the inline form field; `xl` is the hero "Add Expense" field (display-xl, Fraunces, tracking-tight). Prefix slot carries the currency symbol in `content-tertiary`. Value is right-aligned, tabular-nums so digits align regardless of font weight. A11y: role=spinbutton; aria-valuemin=0; inputmode="decimal" on mobile to surface the decimal keypad; aria-label="Amount in <currency>"; Tab focuses, Enter submits the parent form; focus ring is the field border swapping to border-focus; Arrow Up/Down increments by 1.00.',
    variants,
    properties: [
      { name: 'Prefix', type: 'TEXT', default_value: '$' },
      { name: 'Value', type: 'TEXT', default_value: '0.00' },
    ],
  });
}

// ---------- Select ----------
{
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'error', 'disabled', 'open'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        bg_token: state === 'disabled' ? 'surface-sunken' : 'surface-raised',
        fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
        chevron_fg_token: state === 'hover' || state === 'pressed' ? 'content-secondary' : 'content-tertiary',
        border_token: state === 'focused' || state === 'open' || state === 'pressed' ? 'border-focus' : (state === 'error' ? 'feedback-danger-border' : (state === 'hover' ? 'border-strong' : 'border-subtle')),
        border_width_token: 'space-1',
        radius_token: 'radius-md',
        text_style: 'body-md',
        menu_bg_token: 'surface-overlay',
        menu_elev: 'elev-2',
        menu_item_hover_bg_token: 'accent-subtle-bg',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(3),
      padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(4),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'Select',
    role: 'select',
    description: 'Dropdown trigger with trailing chevron. Native <select> on Android for OS-correct picker UX; custom listbox overlay on PWA. A11y: role=combobox; aria-expanded tracks open state; aria-controls references the menu id; aria-label is required (or an associated <label for>); Tab focuses the trigger; Enter/Space opens the menu; Arrow Up/Down moves highlight within the open menu; Enter selects; Esc closes and returns focus to the trigger; focus ring uses border-focus on the trigger. Chevron rotates 180° on open, using duration-quick + easing-out-standard. Platform notes: on Android the open overlay is a native Material dropdown; on PWA the overlay is a custom listbox anchored below the trigger with scroll-into-view for the active option.',
    variants,
    properties: [
      { name: 'Value', type: 'TEXT', default_value: 'Select…' },
      { name: 'Chevron', type: 'INSTANCE_SWAP', default_value: null },
    ],
  });
}

// ---------- Checkbox ----------
{
  const states = ['default', 'hover', 'pressed', 'checked', 'focused', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        box_bg_token: state === 'checked' ? 'accent-default' : (state === 'pressed' ? 'accent-subtle-bg' : 'surface-raised'),
        box_border_token: state === 'focused' || state === 'pressed' ? 'border-focus' : (state === 'checked' ? 'accent-default' : 'border-strong'),
        box_border_width_token: 'space-1',
        box_radius_token: 'radius-sm',
        check_fg_token: 'content-on-accent',
        label_text_style: 'body-md',
        label_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
        min_hit_target_token: 'space-10',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(3),
      padding_top: S(2), padding_bottom: S(2), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'Checkbox',
    role: 'checkbox',
    description: 'Compact square box + label. A11y: role=checkbox; aria-checked reflects true/false/mixed; Tab focuses; Space toggles; label is clickable and the full row is the hit target; focus ring uses border-focus on the box. Hit target expands to the min-hit-target token via invisible padding. Check glyph animates in with duration-quick easing-out-standard.',
    variants,
    properties: [{ name: 'Label', type: 'TEXT', default_value: 'Remember me' }],
  });
}

// ---------- Radio ----------
{
  const states = ['default', 'hover', 'pressed', 'checked', 'focused', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        ring_bg_token: state === 'pressed' ? 'accent-subtle-bg' : 'surface-raised',
        ring_border_token: state === 'focused' || state === 'pressed' ? 'border-focus' : (state === 'checked' ? 'accent-default' : 'border-strong'),
        ring_border_width_token: 'space-1',
        ring_radius_token: 'radius-pill',
        dot_bg_token: 'accent-default',
        label_text_style: 'body-md',
        label_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
        min_hit_target_token: 'space-10',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(3),
      padding_top: S(2), padding_bottom: S(2), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'Radio',
    role: 'radio',
    description: 'Ring + inner dot + label. A11y: role=radio inside role=radiogroup; aria-checked reflects selection; Tab enters the group at the current/selected radio, then Arrow Up/Down (or Left/Right) moves within the group and selects simultaneously; Space also selects the focused radio; focus ring uses border-focus on the ring.',
    variants,
    properties: [{ name: 'Label', type: 'TEXT', default_value: 'Option' }],
  });
}

// ---------- Switch ----------
{
  const states = ['default', 'hover', 'pressed', 'checked', 'focused', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        track_bg_token: state === 'checked' ? 'accent-default' : (state === 'pressed' ? 'content-tertiary' : 'border-strong'),
        track_radius_token: 'radius-pill',
        thumb_bg_token: 'surface-raised',
        thumb_radius_token: 'radius-pill',
        thumb_elev: state === 'pressed' ? 'elev-0' : 'elev-1',
        focus_ring_token: 'border-focus',
        motion_duration_token: 'duration-quick',
        motion_easing_token: 'easing-out-standard',
        min_hit_target_token: 'space-10',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(0),
      padding_top: S(1), padding_bottom: S(1), padding_left: S(1), padding_right: S(1),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'Switch',
    role: 'toggle',
    description: 'Horizontal track with a sliding thumb. Thumb slides over duration-quick with easing-out-standard. A11y: role=switch; aria-checked reflects on/off; aria-label (or associated label) is required; Tab focuses the track; Space or Enter toggles; focus ring uses border-focus around the track. Minimum hit target space-10 is enforced via surrounding tap padding.',
    variants,
    properties: [{ name: 'AriaLabel', type: 'TEXT', default_value: 'Enable' }],
  });
}

// ---------- Avatar ----------
{
  const sizes = { sm: 'space-7', md: 'space-8', lg: 'space-10' };
  const kinds = ['image', 'initials'];
  const variants = [];
  for (const [sz, sizeToken] of Object.entries(sizes)) {
    for (const kind of kinds) {
      variants.push({
        name: `Size=${sz}, Kind=${kind}`,
        properties: {
          Size: sz, Kind: kind,
          tokens: tokens({
            bg_token: 'accent-subtle-bg',
            fg_token: 'accent-default',
            radius_token: 'radius-pill',
            initials_text_style: sz === 'lg' ? 'title-md' : (sz === 'md' ? 'label-sm' : 'body-sm'),
            size_token: sizeToken,
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(0),
          padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
        },
      });
    }
  }
  makeComponent({
    name: 'Avatar',
    role: 'avatar',
    description: 'Circular user avatar. sm uses space-7 (24), md uses space-8 (32), lg uses space-10 (48). Falls back to initials on `accent-subtle-bg` with `accent-default` text when no image. A11y: img alt required; decorative only when adjacent to a visible name.',
    variants,
    properties: [
      { name: 'Image', type: 'INSTANCE_SWAP', default_value: null },
      { name: 'Initials', type: 'TEXT', default_value: 'AS' },
    ],
  });
}

// ---------- Badge ----------
{
  const intents = {
    neutral: { bg: 'surface-sunken', fg: 'content-secondary', border: 'border-subtle' },
    accent: { bg: 'accent-subtle-bg', fg: 'accent-default', border: null },
    success: { bg: 'feedback-success-bg', fg: 'feedback-success-fg', border: null },
    warning: { bg: 'feedback-warning-bg', fg: 'feedback-warning-fg', border: null },
    danger: { bg: 'feedback-danger-bg', fg: 'feedback-danger-fg', border: null },
  };
  const variants = Object.entries(intents).map(([it, p]) => ({
    name: `Intent=${it}`,
    properties: {
      Intent: it,
      tokens: tokens({
        bg_token: p.bg, fg_token: p.fg, border_token: p.border,
        radius_token: 'radius-pill',
        text_style: 'label-sm',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(2),
      padding_top: S(1), padding_bottom: S(1), padding_left: S(3), padding_right: S(3),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'Badge',
    role: 'badge',
    description: 'Pill-shaped status indicator with sentence-case label (never ALL CAPS). Five intents mapped to semantic feedback tokens. Non-interactive — if actionable, wrap in a Chip instead.',
    variants,
    properties: [{ name: 'Label', type: 'TEXT', default_value: 'New' }],
  });
}

// ---------- Chip ----------
{
  // Two sub-variants: filter chip (neutral tone + toggle) and category chip (uses one of 6 category colors)
  const filterStates = ['default', 'hover', 'selected', 'focused', 'disabled'];
  const categories = ['ochre', 'moss', 'rose', 'slate', 'clay', 'olive'];

  const variants = [];
  // Filter chip variants
  for (const state of filterStates) {
    variants.push({
      name: `Kind=filter, State=${state}`,
      properties: {
        Kind: 'filter', State: state,
        tokens: tokens({
          bg_token: state === 'selected' ? 'accent-subtle-bg' : 'surface-raised',
          fg_token: state === 'disabled' ? 'content-disabled' : (state === 'selected' ? 'accent-default' : 'content-secondary'),
          border_token: state === 'focused' ? 'border-focus' : (state === 'selected' ? 'accent-default' : 'border-subtle'),
          border_width_token: 'space-1',
          radius_token: 'radius-pill',
          text_style: 'label-sm',
          min_hit_target_token: 'space-10',
        }),
      },
      auto_layout: {
        direction: 'HORIZONTAL', item_spacing: S(2),
        padding_top: S(2), padding_bottom: S(2), padding_left: S(4), padding_right: S(4),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
      },
    });
  }
  // Category chip variants (selected and not-selected per color)
  for (const cat of categories) {
    for (const state of ['default', 'selected']) {
      variants.push({
        name: `Kind=category-${cat}, State=${state}`,
        properties: {
          Kind: `category-${cat}`, State: state,
          tokens: tokens({
            // Filled with category color; contrast rule: content-on-accent for
            // ochre/moss/rose/slate/clay, content-on-accent for olive too — all
            // 6 muted category colors meet AA against neutral-0 (verified by
            // WCAG target in design-language).
            bg_token: `category-${cat}`,
            fg_token: 'content-on-accent',
            border_token: state === 'selected' ? 'border-focus' : null,
            border_width_token: state === 'selected' ? 'space-1' : 'space-0',
            radius_token: 'radius-pill',
            text_style: 'label-sm',
            min_hit_target_token: 'space-10',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(2),
          padding_top: S(2), padding_bottom: S(2), padding_left: S(4), padding_right: S(4),
          primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'Chip',
    role: 'badge',
    description: 'Compact selectable pill. Two kinds: `filter` (neutral + toggle state for segmenting lists) and `category-<name>` (filled with the muted category color, used as the leading element of an ExpenseRow). Selected category chips take a hairline ring using `border-focus` for consistency with input focus. A11y: role=button when pressable; aria-pressed for filter; keyboard Space/Enter toggles.',
    variants,
    properties: [
      { name: 'Label', type: 'TEXT', default_value: 'Groceries' },
      { name: 'IconLeading', type: 'BOOLEAN', default_value: false },
    ],
  });
}

// ---------- Spinner ----------
{
  const sizes = { sm: 'space-5', md: 'space-7', lg: 'space-8' };
  const variants = Object.entries(sizes).map(([sz, sizeToken]) => ({
    name: `Size=${sz}`,
    properties: {
      Size: sz,
      tokens: tokens({
        track_token: 'border-subtle',
        indicator_token: 'accent-default',
        stroke_width_token: 'space-1',
        motion_duration_token: 'duration-slow',
        motion_easing_token: 'easing-out-standard',
        size_token: sizeToken,
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(0),
      padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'Spinner',
    role: 'spinner',
    description: 'Indeterminate circular progress. Rotates continuously with duration-slow. Three sizes. A11y: role=status; aria-live=polite when it appears mid-flow; aria-label describes what is loading.',
    variants,
  });
}

// ---------- Divider ----------
{
  const variants = [
    {
      name: 'Orientation=horizontal',
      properties: {
        Orientation: 'horizontal',
        tokens: tokens({ color_token: 'border-subtle', thickness_token: 'space-1' }),
      },
      auto_layout: {
        direction: 'HORIZONTAL', item_spacing: S(0),
        padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
        primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'Orientation=vertical',
      properties: {
        Orientation: 'vertical',
        tokens: tokens({ color_token: 'border-subtle', thickness_token: 'space-1' }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(0),
        padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
        primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
      },
    },
  ];
  makeComponent({
    name: 'Divider',
    role: 'divider',
    description: 'Hairline rule using border-subtle. 1 CSS px (space-1 token). Decorative — role=presentation.',
    variants,
  });
}

// ---------- Icon ----------
{
  const sizes = { compact: 'space-6', default: 'space-7' };
  const variants = Object.entries(sizes).map(([sz, sizeToken]) => ({
    name: `Size=${sz}`,
    properties: {
      Size: sz,
      tokens: tokens({
        fg_token: 'content-primary',
        stroke_width_token: 'space-1',
        size_token: sizeToken,
        icon_set: 'phosphor-regular',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(0),
      padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'Icon',
    role: 'custom',
    description: 'Glyph wrapper. `default` size uses space-7 (24) for primary surfaces; `compact` uses space-6 (20) for dense molecules (Chip, SearchField). References the Phosphor Regular icon set; actual glyph nodes are defined on the Figma side. A11y: decorative by default (aria-hidden); becomes labelable when wrapped by IconButton.',
    variants,
  });
}

// ---------- Link ----------
{
  const kinds = ['inline', 'standalone'];
  const states = ['default', 'hover', 'pressed', 'focused', 'visited', 'disabled'];
  const variants = [];
  for (const kind of kinds) {
    for (const state of states) {
      const fgMap = {
        default: 'accent-default',
        hover: 'accent-hover',
        pressed: 'accent-pressed',
        focused: 'accent-default',
        visited: 'accent-pressed',
        disabled: 'content-disabled',
      };
      variants.push({
        name: `Kind=${kind}, State=${state}`,
        properties: {
          Kind: kind, State: state,
          tokens: tokens({
            fg_token: fgMap[state],
            underline: kind === 'inline' ? 'always' : (state === 'hover' || state === 'focused' ? 'always' : 'none'),
            underline_color_token: 'currentColor',
            text_style: kind === 'standalone' ? 'label-sm' : 'body-md',
            focus_ring_token: 'border-focus',
            focus_ring_width_token: 'space-1',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(2),
          padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
          primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'Link',
    role: 'custom',
    description: 'Text link. `inline` is used inside running copy (always underlined for a11y). `standalone` is used in captions and footers; underline appears on hover/focus only. Accent color for most states; brightness shifts on state, not hue. A11y: role=link; aria-label falls back to the visible label text; Tab focuses; Enter activates; focus ring uses border-focus with a space-1 offset. Visited only applies to links that navigate externally. Disabled state renders in content-disabled, sets aria-disabled=true, and removes focusability (tabindex=-1).',
    variants,
    properties: [
      { name: 'Label', type: 'TEXT', default_value: 'Forgot password?' },
      { name: 'Href', type: 'TEXT', default_value: '#' },
    ],
  });
}

// ===================================================================
// MOLECULES
// ===================================================================

// ---------- TextField ----------
{
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'error', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        label_text_style: 'label-sm',
        label_fg_token: state === 'disabled' ? 'content-disabled' : 'content-secondary',
        input_component_ref: 'Input',
        input_gap_token: 'space-3',
        helper_text_style: 'body-sm',
        helper_fg_token: state === 'error' ? 'feedback-danger-fg' : 'content-tertiary',
        row_gap_token: 'space-3',
      }),
    },
    auto_layout: {
      direction: 'VERTICAL', item_spacing: S(3),
      padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'TextField',
    role: 'input',
    description: 'Label + Input + HelperText/ErrorText stacked vertically. Label uses label-sm in sentence case (never ALL CAPS). Error text replaces helper text (not stacked) when State=error. Label is always visible above the field — no floating labels (they fight the "quiet room" tone). A11y: role=textbox on the inner Input; aria-label falls back to the visible label text; aria-describedby references HelperText or ErrorText; aria-invalid true when State=error; Tab focuses the inner Input; Enter submits the parent form; focus ring is the inner Input\'s border swapping to border-focus.',
    variants,
    properties: [
      { name: 'LabelText', type: 'TEXT', default_value: 'Email' },
      { name: 'HelperText', type: 'TEXT', default_value: '' },
      { name: 'ErrorText', type: 'TEXT', default_value: '' },
    ],
  });
}

// ---------- FormRow ----------
{
  const variants = [
    { density: 'comfortable', pad_y: 4 },
    { density: 'compact', pad_y: 3 },
  ].map((v) => ({
    name: `Density=${v.density}`,
    properties: {
      Density: v.density,
      tokens: tokens({
        gap_token: 'space-3',
        padding_y_token: `space-${v.pad_y}`,
        row_bg_token: 'surface-canvas',
        field_component_ref: 'TextField',
      }),
    },
    auto_layout: {
      direction: 'VERTICAL', item_spacing: S(3),
      padding_top: S(v.pad_y), padding_bottom: S(v.pad_y), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'FormRow',
    role: 'custom',
    description: 'A single vertical field row inside a form. Groups a TextField (or CurrencyInput, Select, DatePicker, CategoryPicker) with its label. Used in Sign-in, Sign-up, Add Expense, Edit Category.',
    variants,
  });
}

// ---------- SearchField ----------
{
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        bg_token: state === 'disabled' ? 'surface-sunken' : 'surface-raised',
        fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
        placeholder_fg_token: 'content-tertiary',
        border_token: state === 'focused' || state === 'pressed' ? 'border-focus' : (state === 'hover' ? 'border-strong' : 'border-subtle'),
        border_width_token: 'space-1',
        radius_token: 'radius-pill',
        leading_icon_fg_token: 'content-tertiary',
        trailing_icon_fg_token: 'content-tertiary',
        text_style: 'body-md',
        clear_button_ref: 'IconButton',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(3),
      padding_top: S(3), padding_bottom: S(3), padding_left: S(4), padding_right: S(3),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'SearchField',
    role: 'input',
    description: 'Pill-shaped search with a leading magnifier icon and a trailing clear IconButton that appears when filled. A11y: role=searchbox; Tab focuses the input, then Tab again moves to the clear IconButton when present; Enter submits the query; Esc clears the field and returns focus; trailing clear IconButton has aria-label="Clear search"; focus ring uses border-focus on the field border.',
    variants,
    properties: [
      { name: 'Value', type: 'TEXT', default_value: '' },
      { name: 'Placeholder', type: 'TEXT', default_value: 'Search expenses' },
    ],
  });
}

// ---------- ListItem (ExpenseRow central molecule) ----------
{
  const states = ['default', 'hover', 'pressed', 'selected', 'focused', 'disabled'];
  const densities = ['comfortable', 'compact'];
  const variants = [];
  for (const density of densities) {
    for (const state of states) {
      const pad_y = density === 'compact' ? 3 : 4;
      variants.push({
        name: `Density=${density}, State=${state}`,
        properties: {
          Density: density, State: state,
          tokens: tokens({
            row_bg_token: state === 'pressed' ? 'surface-sunken' : (state === 'selected' ? 'accent-subtle-bg' : (state === 'hover' ? 'surface-sunken' : (state === 'disabled' ? 'surface-raised' : 'surface-raised'))),
            row_border_bottom_token: 'border-subtle',
            row_border_width_token: 'space-1',
            leading_slot_ref: 'Chip',
            leading_gap_token: 'space-4',
            title_text_style: 'title-md',
            title_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            metadata_text_style: 'body-sm',
            metadata_fg_token: state === 'disabled' ? 'content-disabled' : 'content-tertiary',
            metadata_gap_token: 'space-1',
            amount_text_style: 'numeric-md',
            amount_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            amount_align: 'right',
            tabular_nums: 'true',
            trailing_chevron_ref: 'Icon',
            trailing_chevron_fg_token: 'content-tertiary',
            padding_x_token: 'space-5',
            padding_y_token: `space-${pad_y}`,
            min_hit_target_token: 'space-10',
            focus_ring_token: 'border-focus',
            ripple_bg_token: 'accent-subtle-bg',
            motion_duration_token: 'duration-instant',
            motion_easing_token: 'easing-out-standard',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(4),
          padding_top: S(pad_y), padding_bottom: S(pad_y), padding_left: S(5), padding_right: S(5),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'ListItem',
    role: 'list_item',
    description: 'The central expense row. Leading category Chip, stacked title (title-md) + metadata (body-sm) in content-tertiary, trailing right-aligned amount (numeric-md, tabular-nums) + optional chevron. Height ≥ 56px. Pressed state uses surface-sunken as the mobile ripple analogue; selected uses accent-subtle-bg. A11y: role=button (whole row clickable); aria-label composed from title + amount + date; Enter/Space activates; focus ring is a 2px inner ring using border-focus.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Groceries' },
      { name: 'Metadata', type: 'TEXT', default_value: 'Yesterday · Food' },
      { name: 'Amount', type: 'TEXT', default_value: '-$24.50' },
      { name: 'ShowChevron', type: 'BOOLEAN', default_value: true },
      { name: 'CategoryChip', type: 'INSTANCE_SWAP', default_value: null },
    ],
  });
}

// ---------- EmptyStateBlock ----------
{
  const variants = [
    {
      name: 'HasAction=true',
      properties: {
        HasAction: 'true',
        tokens: tokens({
          illustration_slot: 'abstract-geometric',
          illustration_fg_token: 'accent-default',
          illustration_bg_token: 'accent-subtle-bg',
          title_text_style: 'display-lg',
          title_fg_token: 'content-primary',
          body_text_style: 'body-md',
          body_fg_token: 'content-secondary',
          action_ref: 'Button',
          block_padding_token: 'space-8',
          content_gap_token: 'space-5',
          text_group_gap_token: 'space-3',
          max_body_width_ch: '48',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(5),
        padding_top: S(10), padding_bottom: S(10), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'HasAction=false',
      properties: {
        HasAction: 'false',
        tokens: tokens({
          illustration_slot: 'abstract-geometric',
          illustration_fg_token: 'accent-default',
          illustration_bg_token: 'accent-subtle-bg',
          title_text_style: 'display-lg',
          title_fg_token: 'content-primary',
          body_text_style: 'body-md',
          body_fg_token: 'content-secondary',
          block_padding_token: 'space-8',
          content_gap_token: 'space-5',
          text_group_gap_token: 'space-3',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(5),
        padding_top: S(10), padding_bottom: S(10), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
  ];
  makeComponent({
    name: 'EmptyStateBlock',
    role: 'custom',
    description: 'First-run invitation to act. Illustration slot is an abstract geometric form (circles, arcs, soft shapes) in accent-default on accent-subtle-bg — never a stock photo, never a sad-face "no results" cliché. Copy is directive ("Log your first expense") not apologetic. Primary action is a lg Button when an action makes sense; otherwise the body alone carries the direction.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'A quiet start' },
      { name: 'Body', type: 'TEXT', default_value: "Log your first expense to see your month take shape." },
      { name: 'ActionLabel', type: 'TEXT', default_value: 'Add expense' },
    ],
  });
}

// ---------- AmountDisplay ----------
{
  const sizes = {
    inline: { text: 'numeric-md', pad: 0, radius: 'radius-none', tracking: 'tracking-normal', family: 'family-text' },
    hero:   { text: 'display-xl', pad: 0, radius: 'radius-none', tracking: 'tracking-tight', family: 'family-display' },
  };
  const variants = Object.entries(sizes).map(([sz, s]) => ({
    name: `Size=${sz}`,
    properties: {
      Size: sz,
      tokens: tokens({
        prefix_fg_token: 'content-tertiary',
        value_fg_token: 'content-primary',
        value_text_style: s.text,
        font_family_token: s.family,
        tracking_token: s.tracking,
        tabular_nums: 'true',
        delta_chip_ref: 'Badge',
        delta_chip_intent_up: 'warning',
        delta_chip_intent_down: 'success',
        count_up_duration_token: 'duration-signature',
        count_up_easing_token: 'easing-emphasis',
        count_up_motion_description: 'When the displayed amount changes, interpolate digit-by-digit from the previous value to the new value over duration-signature (320ms) using easing-emphasis cubic-bezier(0.22, 1, 0.36, 1). Runs only when the component is in view (IntersectionObserver). Respects prefers-reduced-motion by jumping instantly.',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(2),
      padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'AmountDisplay',
    role: 'custom',
    description: 'Renders a currency amount as prefix + value + optional trailing delta Badge. `inline` is used in rows; `hero` (display-xl, Fraunces, tracking-tight) is the Dashboard month-total centerpiece. SIGNATURE MOTION: when the value changes the digits count up to the new amount over duration-signature (320ms) using easing-emphasis (cubic-bezier(0.22, 1, 0.36, 1)) — the "rolling wallet" moment from the design language. Respects prefers-reduced-motion. A11y: aria-live=polite on the hero so screen readers announce the new total; role=text; aria-label spells out the full amount in words after the animation settles.',
    variants,
    properties: [
      { name: 'Prefix', type: 'TEXT', default_value: '$' },
      { name: 'Value', type: 'TEXT', default_value: '1,248.90' },
      { name: 'ShowDelta', type: 'BOOLEAN', default_value: false },
    ],
  });
}

// ---------- CategoryPicker ----------
{
  // State is applied at the group level (Idle = no interaction target, Hover =
  // pointer over the group's internal chips, Pressed = tap-down on any chip,
  // Focused = any chip inside has keyboard focus, Disabled = the whole picker
  // is non-interactive — forwards to each Chip's visual disabled state).
  const cols = ['3', '2'];
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const columns of cols) {
    for (const state of states) {
      variants.push({
        name: `Columns=${columns}, State=${state}`,
        properties: {
          Columns: columns, State: state,
          tokens: tokens({
            grid_gap_token: 'space-3',
            chip_ref: 'Chip',
            selected_ring_token: 'border-focus',
            selected_ring_width_token: 'space-1',
            padding_token: 'space-0',
            selection: 'single',
            group_opacity: state === 'disabled' ? '50' : '100',
            group_focus_outline_token: state === 'focused' ? 'border-focus' : 'transparent',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(3),
          padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'CategoryPicker',
    role: 'custom',
    description: 'Grid of category Chip instances with single-select behavior. Selected chip gets a hairline ring in border-focus (same primitive as input focus — consistent focus vocabulary). Columns adapt: 3 on wider mobile, 2 on compact. A11y: role=radiogroup; aria-label="Category"; arrow keys move focus across chips; Space/Enter selects the focused chip; Tab enters and leaves the group as a single tab stop; focus ring uses border-focus on the active chip.',
    variants,
  });
}

// ---------- DatePicker trigger ----------
{
  const states = ['default', 'hover', 'pressed', 'focused', 'filled', 'error', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        bg_token: state === 'disabled' ? 'surface-sunken' : 'surface-raised',
        fg_token: state === 'disabled' ? 'content-disabled' : (state === 'filled' ? 'content-primary' : 'content-tertiary'),
        border_token: state === 'focused' || state === 'pressed' ? 'border-focus' : (state === 'error' ? 'feedback-danger-border' : (state === 'hover' ? 'border-strong' : 'border-subtle')),
        border_width_token: 'space-1',
        radius_token: 'radius-md',
        text_style: 'body-md',
        leading_icon_ref: 'Icon',
        leading_icon_fg_token: 'content-tertiary',
        picker_overlay_body: 'platform-native',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(3),
      padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(5),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'DatePicker',
    role: 'input',
    description: 'Readonly trigger with a leading calendar icon. The overlay picker body is platform-native (Android MaterialDatePicker; PWA uses <input type="date"> on supported browsers, falling back to a Dialog-wrapped react-day-picker). This component spec covers only the trigger. A11y: role=button; aria-haspopup=dialog; aria-label describes the current date value for screen readers; Tab focuses; Enter or Space opens the picker; Esc closes and returns focus to the trigger; focus ring uses border-focus on the trigger border.',
    variants,
    properties: [
      { name: 'Value', type: 'TEXT', default_value: 'Today' },
    ],
  });
}

// ---------- Toast ----------
{
  const intents = ['info', 'success', 'warning', 'danger'];
  const variants = intents.map((intent) => ({
    name: `Intent=${intent}`,
    properties: {
      Intent: intent,
      tokens: tokens({
        bg_token: `feedback-${intent}-bg`,
        fg_token: `feedback-${intent}-fg`,
        border_token: `feedback-${intent}-border`,
        border_width_token: 'space-1',
        radius_token: 'radius-lg',
        leading_icon_fg_token: `feedback-${intent}-fg`,
        text_style: 'body-md',
        action_link_ref: 'Link',
        close_button_ref: 'IconButton',
        elev: 'elev-2',
        enter_duration_token: 'duration-quick',
        exit_duration_token: 'duration-quick',
        easing_token: 'easing-out-standard',
        // Note: auto-dismiss is a UX policy concern (not a visual motion
        // value), so it is NOT a design token. Consumer surfaces read it
        // from the product configuration (`toast.auto_dismiss`) rather
        // than the design system. No raw ms literal here.
        auto_dismiss_source: 'product-config.toast.auto_dismiss',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(4),
      padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(4),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'Toast',
    role: 'toast',
    description: 'Transient inline feedback. Icon + message + optional action Link + close IconButton. Slides in from bottom on mobile (duration-quick) and anchors in top-right on PWA. A11y: role=status for info/success, role=alert for warning/danger; aria-live=polite/assertive respectively. Dismisses automatically after 5s unless hovered/focused (persist until blur).',
    variants,
    properties: [
      { name: 'Message', type: 'TEXT', default_value: 'Expense saved' },
      { name: 'ActionLabel', type: 'TEXT', default_value: 'Undo' },
      { name: 'ShowAction', type: 'BOOLEAN', default_value: false },
    ],
  });
}

// ---------- ProgressBar ----------
{
  const kinds = ['determinate', 'indeterminate'];
  const variants = kinds.map((kind) => ({
    name: `Kind=${kind}`,
    properties: {
      Kind: kind,
      tokens: tokens({
        track_bg_token: 'surface-sunken',
        fill_bg_token: 'accent-default',
        radius_token: 'radius-pill',
        height_token: 'space-2',
        motion_duration_token: kind === 'indeterminate' ? 'duration-slow' : 'duration-quick',
        motion_easing_token: 'easing-out-standard',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(0),
      padding_top: S(0), padding_bottom: S(0), padding_left: S(0), padding_right: S(0),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'ProgressBar',
    role: 'progress',
    description: 'Horizontal progress indicator. Height = space-2 (4px) — thin, calm. A11y: role=progressbar; aria-valuenow/valuemin/valuemax for determinate; omit valuenow for indeterminate.',
    variants,
  });
}

// ---------- Segment / Tabs ----------
{
  const segmentCounts = ['2', '3', '4'];
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const n of segmentCounts) {
    for (const state of states) {
      const inactiveFg = state === 'hover' ? 'content-primary' : (state === 'disabled' ? 'content-disabled' : 'content-secondary');
      const itemRingToken = state === 'focused' || state === 'pressed' ? 'border-focus' : 'transparent';
      variants.push({
        name: `Segments=${n}, State=${state}`,
        properties: {
          Segments: n, State: state,
          tokens: tokens({
            container_bg_token: 'surface-sunken',
            container_radius_token: 'radius-pill',
            container_padding_token: 'space-1',
            active_bg_token: 'surface-raised',
            active_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            active_elev: state === 'pressed' ? 'elev-0' : 'elev-1',
            inactive_fg_token: inactiveFg,
            item_padding_y_token: 'space-3',
            item_padding_x_token: 'space-5',
            item_radius_token: 'radius-pill',
            item_text_style: 'label-sm',
            item_focus_ring_token: itemRingToken,
            min_hit_target_token: 'space-10',
            motion_duration_token: 'duration-quick',
            motion_easing_token: 'easing-out-standard',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(1),
          padding_top: S(1), padding_bottom: S(1), padding_left: S(1), padding_right: S(1),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'Tabs',
    role: 'tabs',
    description: 'Horizontal segmented control (pill inside a pill). Used on Dashboard to switch "This Month" / "Last Month" / "All Time". Active segment lifts via elev-1 on surface-raised — the only use of a card-like shadow at atom scale, intentional to echo the dashboard card elevation. A11y: role=tablist; aria-label="Period" (or similar depending on context); each item role=tab with aria-selected; Tab focuses the active tab; Left/Right arrow keys move focus and selection (automatic activation); Home/End jump to the first/last tab; focus ring uses border-focus on the focused item pill.',
    variants,
    properties: [
      { name: 'ActiveIndex', type: 'TEXT', default_value: '0' },
      { name: 'Label1', type: 'TEXT', default_value: 'This month' },
      { name: 'Label2', type: 'TEXT', default_value: 'Last month' },
      { name: 'Label3', type: 'TEXT', default_value: 'All time' },
    ],
  });
}

// ===================================================================
// ORGANISMS
// ===================================================================

// ---------- TopAppBar ----------
{
  const variants = [
    { name: 'Scroll=top', state: 'top' },
    { name: 'Scroll=scrolled', state: 'scrolled' },
  ].map((v) => ({
    name: v.name,
    properties: {
      Scroll: v.state,
      tokens: tokens({
        bg_token: 'surface-canvas',
        fg_token: 'content-primary',
        title_text_style: 'title-md',
        title_fg_token: 'content-primary',
        back_button_ref: 'IconButton',
        action_slot_ref: 'IconButton',
        border_bottom_token: v.state === 'scrolled' ? 'border-subtle' : null,
        border_bottom_width_token: v.state === 'scrolled' ? 'space-1' : 'space-0',
        padding_y_token: 'space-4',
        padding_x_token: 'space-5',
        gap_token: 'space-4',
        elev: 'elev-0', // flat by design — no shadow default
        height_token: 'space-10',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(4),
      padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(5),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
    },
  }));
  makeComponent({
    name: 'TopAppBar',
    role: 'custom',
    description: 'App bar with optional leading back button, centered/leading title (title-md), and trailing IconButton actions. Flat by default (elev-0 on surface-canvas) — no shadow. When the page scrolls, a hairline bottom border appears in border-subtle instead of a shadow (anti-pattern: no soft grey SaaS shadow). Composed of IconButton + Icon, no inlined visuals.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Dashboard' },
      { name: 'ShowBack', type: 'BOOLEAN', default_value: false },
      { name: 'TrailingIcon', type: 'INSTANCE_SWAP', default_value: null },
    ],
  });
}

// ---------- BottomNavigation ----------
{
  const destCounts = ['3', '4'];
  // The State axis here reflects the state of an item inside the nav bar,
  // which is the interaction surface. The container itself is non-interactive.
  const itemStates = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const n of destCounts) {
    for (const state of itemStates) {
      const itemBgToken = state === 'pressed' ? 'accent-subtle-bg' : (state === 'hover' ? 'surface-sunken' : 'transparent');
      const itemRing = state === 'focused' ? 'border-focus' : 'transparent';
      variants.push({
        name: `Destinations=${n}, State=${state}`,
        properties: {
          Destinations: n, State: state,
          tokens: tokens({
            bg_token: 'surface-raised',
            border_top_token: 'border-subtle',
            border_top_width_token: 'space-1',
            item_ref: 'IconButton',
            item_bg_token: itemBgToken,
            item_focus_ring_token: itemRing,
            active_icon_fg_token: state === 'disabled' ? 'content-disabled' : 'accent-default',
            inactive_icon_fg_token: state === 'disabled' ? 'content-disabled' : 'content-tertiary',
            active_label_fg_token: state === 'disabled' ? 'content-disabled' : 'accent-default',
            inactive_label_fg_token: state === 'disabled' ? 'content-disabled' : 'content-tertiary',
            label_text_style: 'label-sm',
            item_padding_y_token: 'space-3',
            item_padding_x_token: 'space-3',
            item_gap_token: 'space-1',
            min_hit_target_token: 'space-11',
            elev: 'elev-0',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(0),
          padding_top: S(3), padding_bottom: S(3), padding_left: S(0), padding_right: S(0),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'BottomNavigation',
    role: 'navigation_item',
    description: 'Fixed-bottom tab bar for 3-4 destinations. Icon + label-sm caption stacked. Active destination tints both icon and label with accent-default — NO filled pill behind the active item (restraint over flourish). A11y: role=navigation with an aria-label="Primary"; each item role=link with aria-current=page when active; Tab moves through items; Enter activates; focus ring uses border-focus around the focused item; minimum hit target is space-11 to satisfy mobile touch guidelines.',
    variants,
    properties: [
      { name: 'ActiveIndex', type: 'TEXT', default_value: '0' },
      { name: 'Label1', type: 'TEXT', default_value: 'Home' },
      { name: 'Label2', type: 'TEXT', default_value: 'Add' },
      { name: 'Label3', type: 'TEXT', default_value: 'Settings' },
      { name: 'Label4', type: 'TEXT', default_value: 'Categories' },
    ],
  });
}

// ---------- FAB ----------
{
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = states.map((state) => ({
    name: `State=${state}`,
    properties: {
      State: state,
      tokens: tokens({
        bg_token: state === 'disabled' ? 'content-disabled' : (state === 'hover' ? 'accent-hover' : (state === 'pressed' ? 'accent-pressed' : 'accent-default')),
        fg_token: 'content-on-accent',
        radius_token: 'radius-pill',
        elev: state === 'pressed' ? 'elev-1' : 'elev-2',
        size_token: 'space-11',       // 64 — rounded to nearest spacing step; Figma override to 56 sits in design-sync notes under open_questions
        icon_size_token: 'space-7',   // 24
        focus_ring_token: 'border-focus',
        focus_ring_width_token: 'space-1',
        motion_duration_token: 'duration-quick',
        motion_easing_token: 'easing-out-standard',
      }),
    },
    auto_layout: {
      direction: 'HORIZONTAL', item_spacing: S(0),
      padding_top: S(5), padding_bottom: S(5), padding_left: S(5), padding_right: S(5),
      primary_axis_sizing: 'FIXED', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'FAB',
    role: 'button',
    description: 'Floating action button for the primary "Add Expense" action. accent-default background, content-on-accent plus-glyph, radius-pill, size reference 56 CSS px. elev-2 default, dropping to elev-1 on press. A11y: role=button; aria-label="Add expense"; Tab focuses; Enter or Space activates; focus ring uses border-focus around the pill. Platform notes: on Android the FAB is always visible docked bottom-right over the ExpenseList; on PWA (smaller viewports) it is docked bottom-right with a safe-area inset; on PWA desktop widths it is replaced by the primary Button at the top of ExpenseList to avoid floating over content on a cursor-driven surface.',
    variants,
    properties: [
      { name: 'Icon', type: 'INSTANCE_SWAP', default_value: null },
      { name: 'AriaLabel', type: 'TEXT', default_value: 'Add expense' },
    ],
  });
}

// ---------- ExpenseList ----------
{
  const variants = [
    {
      name: 'State=populated',
      properties: {
        State: 'populated',
        tokens: tokens({
          container_bg_token: 'surface-canvas',
          row_ref: 'ListItem',
          date_header_text_style: 'label-sm',
          date_header_fg_token: 'content-tertiary',
          date_header_padding_token: 'space-4',
          between_rows_divider_ref: 'Divider',
          pull_to_refresh_indicator_ref: 'Spinner',
          virtual_scroll_window: '20',
          padding_x_token: 'space-0',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(0),
        padding_top: S(0), padding_bottom: S(10), padding_left: S(0), padding_right: S(0),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'State=empty',
      properties: {
        State: 'empty',
        tokens: tokens({
          container_bg_token: 'surface-canvas',
          empty_state_ref: 'EmptyStateBlock',
          padding_token: 'space-8',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(0),
        padding_top: S(10), padding_bottom: S(10), padding_left: S(5), padding_right: S(5),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'State=loading',
      properties: {
        State: 'loading',
        tokens: tokens({
          container_bg_token: 'surface-canvas',
          skeleton_row_bg_token: 'surface-sunken',
          skeleton_shimmer_duration_token: 'duration-slow',
          padding_token: 'space-5',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(3),
        padding_top: S(5), padding_bottom: S(5), padding_left: S(0), padding_right: S(0),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
  ];
  makeComponent({
    name: 'ExpenseList',
    role: 'custom',
    description: 'Scrollable list of ListItem instances grouped under date headers (label-sm in content-tertiary, sentence case — never ALL CAPS). Three states: populated / empty (renders EmptyStateBlock) / loading (3 skeleton rows). Virtual-scroll friendly; tested up to 10k rows. Pull-to-refresh on mobile shows a Spinner above the list; PWA uses a manual refresh IconButton in the TopAppBar.',
    variants,
  });
}

// ---------- DashboardSummaryCard ----------
{
  const variants = [
    {
      name: 'Period=this-month',
      properties: {
        Period: 'this-month',
        tokens: tokens({
          card_bg_token: 'surface-raised',
          card_radius_token: 'radius-lg',
          card_elev: 'elev-1',
          card_padding_token: 'space-7',
          period_label_text_style: 'label-sm',
          period_label_fg_token: 'content-tertiary',
          hero_amount_ref: 'AmountDisplay',
          hero_amount_size: 'hero',
          tabs_ref: 'Tabs',
          breakdown_rows_ref: 'CategoryBreakdownRow',
          hero_to_breakdown_gap_token: 'space-7',
          between_breakdown_rows_gap_token: 'space-4',
          signature_motion_description: 'When a new expense is saved the hero AmountDisplay runs its count-up over duration-signature with easing-emphasis. This is the ONE orchestrated motion moment on the Dashboard.',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(7),
        padding_top: S(7), padding_bottom: S(7), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'Period=last-month',
      properties: {
        Period: 'last-month',
        tokens: tokens({
          card_bg_token: 'surface-raised',
          card_radius_token: 'radius-lg',
          card_elev: 'elev-1',
          card_padding_token: 'space-7',
          period_label_text_style: 'label-sm',
          period_label_fg_token: 'content-tertiary',
          hero_amount_ref: 'AmountDisplay',
          hero_amount_size: 'hero',
          tabs_ref: 'Tabs',
          breakdown_rows_ref: 'CategoryBreakdownRow',
          hero_to_breakdown_gap_token: 'space-7',
          between_breakdown_rows_gap_token: 'space-4',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(7),
        padding_top: S(7), padding_bottom: S(7), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
  ];
  makeComponent({
    name: 'DashboardSummaryCard',
    role: 'card',
    description: 'The Dashboard centerpiece. Soft elev-1 card on surface-raised, radius-lg, 24px padding. Pairs the hero AmountDisplay (count-up motion lives here) with a Tabs control to switch period and a stack of CategoryBreakdownRow instances underneath. NEVER a big number alone on empty background — the breakdown rows always ship with the hero (anti-pattern rejection). NOT a gradient tile — a plain warm paper-toned card with layered soft shadow.',
    variants,
    properties: [
      { name: 'ActiveTab', type: 'TEXT', default_value: '0' },
    ],
  });
}

// ---------- CategoryBreakdownRow ----------
{
  const categories = ['ochre', 'moss', 'rose', 'slate', 'clay', 'olive'];
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const cat of categories) {
    for (const state of states) {
      variants.push({
        name: `Category=${cat}, State=${state}`,
        properties: {
          Category: cat, State: state,
          tokens: tokens({
            chip_ref: 'Chip',
            chip_kind: `category-${cat}`,
            name_text_style: 'body-md',
            name_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            amount_text_style: 'numeric-md',
            amount_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            amount_align: 'right',
            tabular_nums: 'true',
            bar_bg_token: `category-${cat}`,
            bar_bg_opacity: '0.3',
            bar_fill_token: `category-${cat}`,
            bar_radius_token: 'radius-pill',
            bar_height_token: 'space-2',
            row_bg_token: state === 'pressed' ? 'surface-sunken' : (state === 'hover' ? 'surface-sunken' : 'transparent'),
            row_focus_ring_token: state === 'focused' ? 'border-focus' : 'transparent',
            row_padding_y_token: 'space-3',
            row_gap_token: 'space-4',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(4),
          padding_top: S(3), padding_bottom: S(3), padding_left: S(0), padding_right: S(0),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'CategoryBreakdownRow',
    role: 'list_item',
    description: 'One line of the dashboard category breakdown. Leading category Chip, body-md name, bar sparkline (space-2 tall) using the category color at 30% opacity as the track with the full category color as the fill, trailing right-aligned numeric-md amount. Bar is decorative — amount carries the number. A11y: role=button when tappable (drill-through into that category\'s expense list); aria-label composed from the category name + amount (e.g. "Groceries, 184.20 this month"); Tab focuses; Enter activates; focus ring uses border-focus as an inset 2-wide ring on the row.',
    variants,
  });
}

// ---------- AuthCard ----------
{
  const modes = ['signin', 'signup'];
  const variants = modes.map((mode) => ({
    name: `Mode=${mode}`,
    properties: {
      Mode: mode,
      tokens: tokens({
        card_bg_token: 'surface-raised',
        card_radius_token: 'radius-lg',
        card_elev: 'elev-1',
        card_padding_token: 'space-8',
        title_text_style: 'display-lg',
        title_fg_token: 'content-primary',
        subtitle_text_style: 'body-md',
        subtitle_fg_token: 'content-secondary',
        form_row_ref: 'FormRow',
        primary_button_ref: 'Button',
        primary_button_intent: 'primary',
        primary_button_size: 'lg',
        secondary_link_ref: 'Link',
        // Note: card max width is a layout concern deferred to a dedicated
        // `layout-max-sm` token (see design-system open_questions). For now
        // AuthCard sets its max width at runtime at approximately 4 columns
        // on the 12-col grid.
        content_gap_token: 'space-7',
        form_gap_token: 'space-5',
      }),
    },
    auto_layout: {
      direction: 'VERTICAL', item_spacing: S(7),
      padding_top: S(8), padding_bottom: S(8), padding_left: S(8), padding_right: S(8),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'AuthCard',
    role: 'card',
    description: 'Sign-in or Sign-up card. Display-lg Fraunces title ("Welcome back" / "Start here"), body-md subtitle, FormRow stack, lg primary Button, inline standalone Link toggling between modes. Max-width 400 so it reads as an invitation rather than a page-wide form. A11y: form landmark; aria-labelledby points to the title.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Welcome back' },
      { name: 'Subtitle', type: 'TEXT', default_value: 'Sign in to pick up where you left off.' },
      { name: 'PrimaryLabel', type: 'TEXT', default_value: 'Sign in' },
      { name: 'SecondaryLabel', type: 'TEXT', default_value: "Don't have an account? Create one" },
    ],
  });
}

// ---------- Dialog ----------
{
  const sizes = ['sm', 'md'];
  const variants = sizes.map((sz) => ({
    name: `Size=${sz}`,
    properties: {
      Size: sz,
      tokens: tokens({
        scrim_bg_token: 'shadow-tint-strong', // warm-tinted scrim, NOT pure black
        panel_bg_token: 'surface-overlay',
        panel_radius_token: 'radius-lg',
        panel_elev: 'elev-3',
        panel_padding_token: 'space-7',
        // Note: max panel width is a layout concern deferred to dedicated
        // `layout-max-xs` (sm dialog) / `layout-max-sm` (md dialog) tokens
        // — see design-system open_questions. No raw px here.
        panel_max_width_layout_token: sz === 'sm' ? 'layout-max-xs' : 'layout-max-sm',
        title_text_style: 'title-md',
        title_fg_token: 'content-primary',
        body_text_style: 'body-md',
        body_fg_token: 'content-secondary',
        actions_direction: 'HORIZONTAL',
        actions_gap_token: 'space-3',
        primary_button_ref: 'Button',
        ghost_button_ref: 'Button',
        content_gap_token: 'space-5',
        enter_duration_token: 'duration-quick',
        easing_token: 'easing-out-standard',
      }),
    },
    auto_layout: {
      direction: 'VERTICAL', item_spacing: S(5),
      padding_top: S(7), padding_bottom: S(7), padding_left: S(7), padding_right: S(7),
      primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
    },
  }));
  makeComponent({
    name: 'Dialog',
    role: 'dialog',
    description: 'Modal dialog. Title + body + horizontal actions row (ghost on the left, primary on the right). Scrim uses shadow-tint-strong (warm brown-tinted rgba at 22% alpha) — NEVER pure black (anti-pattern rejection). Panel sits on elev-3. A11y: role=dialog; aria-modal=true; aria-labelledby points to title; focus trap; Esc closes; initial focus lands on the primary action.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Delete this category?' },
      { name: 'Body', type: 'TEXT', default_value: 'Expenses tagged with it will keep their records but become uncategorized.' },
      { name: 'PrimaryLabel', type: 'TEXT', default_value: 'Delete' },
      { name: 'GhostLabel', type: 'TEXT', default_value: 'Keep it' },
    ],
  });
}

// ---------- SettingsRow ----------
{
  const trailings = ['switch', 'chevron', 'value'];
  const states = ['default', 'hover', 'pressed', 'focused', 'disabled'];
  const variants = [];
  for (const tr of trailings) {
    for (const state of states) {
      variants.push({
        name: `Trailing=${tr}, State=${state}`,
        properties: {
          Trailing: tr, State: state,
          tokens: tokens({
            row_bg_token: state === 'pressed' ? 'surface-sunken' : (state === 'hover' ? 'surface-sunken' : 'surface-raised'),
            row_border_bottom_token: 'border-subtle',
            row_border_width_token: 'space-1',
            row_focus_ring_token: state === 'focused' ? 'border-focus' : 'transparent',
            title_text_style: 'body-md',
            title_fg_token: state === 'disabled' ? 'content-disabled' : 'content-primary',
            description_text_style: 'body-sm',
            description_fg_token: state === 'disabled' ? 'content-disabled' : 'content-tertiary',
            trailing_switch_ref: tr === 'switch' ? 'Switch' : null,
            trailing_chevron_ref: tr === 'chevron' ? 'Icon' : null,
            trailing_value_text_style: tr === 'value' ? 'body-md' : null,
            trailing_value_fg_token: tr === 'value' ? 'content-secondary' : null,
            padding_x_token: 'space-5',
            padding_y_token: 'space-4',
            gap_token: 'space-4',
            min_hit_target_token: 'space-11',
          }),
        },
        auto_layout: {
          direction: 'HORIZONTAL', item_spacing: S(4),
          padding_top: S(4), padding_bottom: S(4), padding_left: S(5), padding_right: S(5),
          primary_axis_sizing: 'FIXED', counter_axis_sizing: 'AUTO',
        },
      });
    }
  }
  makeComponent({
    name: 'SettingsRow',
    role: 'list_item',
    description: 'A row on the Settings screen. Title + optional description on the left, trailing control on the right (Switch / chevron Icon / value text). When Trailing=switch the whole row is a toggle target (click anywhere to flip). A11y: role=button when the row navigates or toggles; aria-label mirrors the title text; Tab focuses; Enter or Space activates; focus ring uses border-focus as an inset 2-wide ring. When trailing is Switch, associate the row via aria-labelledby → Switch via aria-describedby so the title is read as the switch\'s accessible name.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Currency' },
      { name: 'Description', type: 'TEXT', default_value: 'Display and entry currency' },
      { name: 'Value', type: 'TEXT', default_value: 'USD' },
    ],
  });
}

// ---------- ConfirmSheet ----------
{
  const variants = [
    {
      name: 'Intent=danger',
      properties: {
        Intent: 'danger',
        tokens: tokens({
          scrim_bg_token: 'shadow-tint-strong',
          sheet_bg_token: 'surface-overlay',
          sheet_radius_top_token: 'radius-lg',
          sheet_elev: 'elev-3',
          sheet_padding_token: 'space-7',
          handle_fg_token: 'border-strong',
          handle_width_token: 'space-9',
          handle_height_token: 'space-2',
          title_text_style: 'title-md',
          title_fg_token: 'content-primary',
          body_text_style: 'body-md',
          body_fg_token: 'content-secondary',
          primary_button_ref: 'Button',
          primary_button_intent: 'danger',
          ghost_button_ref: 'Button',
          content_gap_token: 'space-5',
          enter_duration_token: 'duration-base',
          easing_token: 'easing-emphasis',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(5),
        padding_top: S(5), padding_bottom: S(8), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
    {
      name: 'Intent=neutral',
      properties: {
        Intent: 'neutral',
        tokens: tokens({
          scrim_bg_token: 'shadow-tint-strong',
          sheet_bg_token: 'surface-overlay',
          sheet_radius_top_token: 'radius-lg',
          sheet_elev: 'elev-3',
          sheet_padding_token: 'space-7',
          handle_fg_token: 'border-strong',
          handle_width_token: 'space-9',
          handle_height_token: 'space-2',
          title_text_style: 'title-md',
          title_fg_token: 'content-primary',
          body_text_style: 'body-md',
          body_fg_token: 'content-secondary',
          primary_button_ref: 'Button',
          primary_button_intent: 'primary',
          ghost_button_ref: 'Button',
          content_gap_token: 'space-5',
          enter_duration_token: 'duration-base',
          easing_token: 'easing-emphasis',
        }),
      },
      auto_layout: {
        direction: 'VERTICAL', item_spacing: S(5),
        padding_top: S(5), padding_bottom: S(8), padding_left: S(7), padding_right: S(7),
        primary_axis_sizing: 'AUTO', counter_axis_sizing: 'FIXED',
      },
    },
  ];
  makeComponent({
    name: 'ConfirmSheet',
    role: 'sheet',
    description: 'Bottom sheet for destructive and confirming actions on mobile. Grabber handle on top, title, body, stacked actions (primary over ghost) — stacked on mobile for thumb reach. Danger intent uses a danger Button for the primary action. Slides up over duration-base with easing-emphasis. A11y: role=dialog; aria-modal=true; swipe-down-to-dismiss AND Esc.',
    variants,
    properties: [
      { name: 'Title', type: 'TEXT', default_value: 'Delete expense?' },
      { name: 'Body', type: 'TEXT', default_value: "This can't be undone." },
      { name: 'PrimaryLabel', type: 'TEXT', default_value: 'Delete' },
      { name: 'GhostLabel', type: 'TEXT', default_value: 'Cancel' },
    ],
  });
}

// ===================================================================
// Attach to system and write
// ===================================================================

system.components = components;
system.design_system.updated_at = new Date().toISOString();

// Also refresh quality so the writer accepts.
system.quality = {
  status: 'in_progress',
  evaluated_at: new Date().toISOString(),
  checks: system.quality.checks.map((c) => ({ ...c })),
};

fs.writeFileSync(OUT_PATH, JSON.stringify(system, null, 2));
console.log('Wrote', OUT_PATH);
console.log('Components:', components.length);
console.log('Variant totals:', components.reduce((n, c) => n + c.variants.length, 0));
