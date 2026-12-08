---
name: TumbuhSehat Posyandu
colors:
  surface: '#f7f9fb'
  surface-dim: '#d8dadc'
  surface-bright: '#f7f9fb'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f2f4f6'
  surface-container: '#eceef0'
  surface-container-high: '#e6e8ea'
  surface-container-highest: '#e0e3e5'
  on-surface: '#191c1e'
  on-surface-variant: '#41493e'
  inverse-surface: '#2d3133'
  inverse-on-surface: '#eff1f3'
  outline: '#717a6d'
  outline-variant: '#c0c9bb'
  surface-tint: '#2a6b2c'
  primary: '#00450d'
  on-primary: '#ffffff'
  primary-container: '#1b5e20'
  on-primary-container: '#90d689'
  inverse-primary: '#91d78a'
  secondary: '#1b6d24'
  on-secondary: '#ffffff'
  secondary-container: '#a0f399'
  on-secondary-container: '#217128'
  tertiary: '#6c2200'
  on-tertiary: '#ffffff'
  tertiary-container: '#933100'
  on-tertiary-container: '#ffb498'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#acf4a4'
  primary-fixed-dim: '#91d78a'
  on-primary-fixed: '#002203'
  on-primary-fixed-variant: '#0c5216'
  secondary-fixed: '#a3f69c'
  secondary-fixed-dim: '#88d982'
  on-secondary-fixed: '#002204'
  on-secondary-fixed-variant: '#005312'
  tertiary-fixed: '#ffdbcf'
  tertiary-fixed-dim: '#ffb59a'
  on-tertiary-fixed: '#380d00'
  on-tertiary-fixed-variant: '#802a00'
  background: '#f7f9fb'
  on-background: '#191c1e'
  surface-variant: '#e0e3e5'
typography:
  headline-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
  headline-lg-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 26px
    fontWeight: '700'
    lineHeight: 34px
  headline-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 22px
    fontWeight: '600'
    lineHeight: 28px
  headline-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  label-lg:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
  label-md:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
  label-sm:
    fontFamily: Inter
    fontSize: 10px
    fontWeight: '700'
    lineHeight: 14px
    letterSpacing: 0.5px
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-sm: 0.75rem
  margin: 1rem
  margin-tablet: 1.5rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2rem
---

## Brand & Style

The design system establishes a high-trust, resilient mobile health experience for community health workers (Kader Posyandu). Serving as a frontline field operational tool and offline sync hub, the system blends the warm, nurturing care of maternal and child wellness with institutional reliability. The UI projects calm clarity under high-pressure clinical field conditions—ensuring anthropometric data recording (weight, height, head circumference) is rapid, legible in direct sunlight, and error-resistant.

The aesthetic philosophy draws heavily from **Modern Material 3 and Jetpack Compose**, tailored with clean card ergonomics, tactile pill-shaped status indicators, and confident typographic rhythm. It balances structural utility with humane warmth, turning complex developmental tracking into easily scannable, reassuring visual milestones.

## Colors

Extracted directly from the community growth emblem, the palette relies on deep botanical greens grounded in vitality, complemented by warm energetic signals:

- **Primary (`#1B5E20`)**: Deep Forest Green establishes authority, stability, and primary navigation actions, ensuring strong contrast against light backdrops.
- **Secondary (`#2E7D32` & `#4CAF50`)**: Vibrant Leaf Green signifies thriving child growth, successful biometric assessments, and positive sync completions.
- **Tertiary Accent (`#E65100`)**: Warm Vitality Orange highlights pending sync queues, alert thresholds, follow-up flags, and primary Floating Action Buttons (FABs).
- **Supporting Accent (`#D4AF37`)**: Soft Golden Tan serves as an auxiliary badge background for mild nutritional warnings, advisory states, and historical data tags.
- **Canvas & Surfaces**: Clean background `#F8FAFC` keeps glare minimal in outdoor conditions, framed by pure `#FFFFFF` card surfaces bounded by `#E2E8F0` hairline borders.

## Typography

Typography prioritizes functional legibility under rapid field data entry. **Plus Jakarta Sans** provides a warm, modern character to section titles, child profile headers, and hero metrics. **Inter** handles all narrative copy, form controls, and status chips.

For anthropometric data tables (e.g., weight in kg, height in cm, z-score percentiles), `font-feature-settings: "tnum" 1` (tabular lining figures) must be enforced across all numeric representations to maintain strict vertical scanning alignment across growth records.

## Layout & Spacing

The system is built on an adaptable 4-to-8 column fluid layout for Android smartphones and handheld tablets:
- **Mobile Handsets (<600dp)**: 4 columns, 16dp margins, 12dp–16dp gutters. Content stacks vertically with full-width action sheets and cards.
- **Tablets (600dp–840dp)**: 8 columns, 24dp margins, 16dp gutters. Enables a split-view structure pairing child roster lists with real-time anthropometric telemetry.

All layout spacing and component paddings observe an 8dp baseline grid (with 4dp sub-steps), accommodating finger tapping zones of at least 48x48dp for outdoor fieldwork with single-hand usage.

## Elevation & Depth

Visual hierarchy leverages crisp surface-container stacking combined with subtle ambient shadows inspired by Compose `CardDefaults.elevatedCardElevation`:

- **Resting Layer (Level 0)**: Background `#F8FAFC`, flat without elevation.
- **Card Surfaces (Level 1)**: Base child cards, registry lists, and metric containers rest at 1dp to 2dp elevation, defined by an extra-diffused drop shadow (`0 2px 6px rgba(27, 94, 32, 0.04)`) paired with a crisp 1dp outline `#E2E8F0`.
- **Raised Interactive Surfaces (Level 2)**: Persistent bottom navigation, modal sync sheets, and sticky date selectors float at 4dp to 6dp elevation (`0 4px 14px rgba(15, 23, 42, 0.08)`).
- **Floating Controls (Level 3)**: Quick-entry FABs and offline sync notification snackbars possess 8dp elevation with a warm amber-green tinted shadow (`0 8px 24px rgba(230, 81, 0, 0.18)`), indicating immediate priority.

## Shapes

The interface embraces a friendly, tactile geometric curvature aligned with modern Jetpack Compose token scales:
- **Standard Surfaces & Cards**: `rounded-lg` (16dp / 1rem) offering gentle enclosure without wasting corner screen real estate.
- **Inputs & Dropdowns**: `rounded` (8dp / 0.5rem) providing clear mechanical boundaries for touch recognition.
- **Pill Elements**: Full circular radii (9999px / pill) dedicated strictly to metadata tags, offline sync badges, KMS growth status indicators, and button components.

## Components

- **Offline Sync Indicator**: A prominent pill badge in the app header displaying connection status. State: Green `#2E7D32` (Synced), Orange `#E65100` (Pending Local Records with queue count), Grey `#64748B` (Offline mode). Features a rotating sync icon when synchronizing with Puskesmas servers.
- **Anthropometric Measurement Cards**: White surface cards encased in `#E2E8F0` containing segmented metrics: Berat Badan (kg), Tinggi/Panjang Badan (cm), Lingkar Kepala (cm). Includes tabular typography, delta pills indicating gain/loss, and a micro-sparkline of the WHO Growth Chart.
- **Buttons**:
  - *Primary*: Forest Green (`#1B5E20`) filled button, white text, 48dp height, rounded 12dp.
  - *Secondary / Tonal*: Soft green tint (`#E8F5E9`), dark green text.
  - *Accent Action*: Vitality Orange (`#E65100`) for "Timbang & Ukur" quick log action.
- **Status & Growth Chips**: High-visibility pill chips communicating stunting/growth statuses:
  - *Gizi Baik / Normal*: `#E8F5E9` background, `#2E7D32` text.
  - *Perlu Perhatian / Warning*: `#FFF8E1` background, `#D4AF37` / `#B78103` text.
  - *Risiko / Gizi Buruk*: `#FBE9E7` background, `#D84315` text.
- **Input Fields**: Outlined Compose text fields with prominent unit suffixes (`kg`, `cm`), large legible input figures, and immediate tactile feedback.
- **Bottom Navigation**: Fixed bar featuring 4 key tabs: *Beranda*, *Pencatatan Kader*, *Antrean Posyandu*, and *Sync & Laporan*, rendered with pill selection indicators.