import {getAllColors} from "./colorTools"

const palette = {
  // Neutrals - Even Realities dark aesthetic
  neutral900: "#FFFFFF",
  neutral800: "#E8E8E8",
  neutral700: "#B0B0B0",
  neutral600: "#8A8A8A",
  neutral500: "#666666",
  neutral400: "#444444",
  neutral300: "#363636",
  neutral200: "#2C2C2E",
  neutral100: "#1C1C1E",

  // Primary - Yellow accent from Even app
  primary900: "#FFFDE0",
  primary800: "#FFF9B0",
  primary700: "#FEF991",
  primary600: "#FEF680",
  primary500: "#FEF991",
  primary400: "#E8E080",
  primary300: "#D0C860",
  primary200: "#3A3820",
  primary100: "#2A2810",

  // Secondary
  secondary900: "#F0F0F0",
  secondary800: "#E0E0E0",
  secondary700: "#D0D0D0",
  secondary600: "#C0C0C0",
  secondary500: "#A0A0A0",
  secondary400: "#808080",
  secondary300: "#606060",
  secondary200: "#404040",
  secondary100: "#303030",

  // Accent
  accent900: "#FFF8F0",
  accent800: "#FFF4E6",
  accent700: "#FFEED4",
  accent600: "#FFE6C2",
  accent500: "#FFDEB0",
  accent400: "#FFD49E",
  accent300: "#FFCA8C",
  accent200: "#FFC07A",
  accent100: "#FFB668",

  // Angry/Error
  angry100: "#F2D6CD",
  angry500: "#FF4444",
  angry600: "#FF6B6B",

  // Success
  success500: "#4CAF50",
  success100: "#4CAF50",

  // Pure colors
  black: "#000000",
  white: "#FFFFFF",
  transparent: "rgba(0, 0, 0, 0)",

  // Even-style unique colors
  darkBlue1: "#1C1C1E",
  darkBlue2: "#141414",
  darkBlue3: "#0A0A0A",
  darkBlue4: "#2C2C2E",
  darkBlue5: "#363636",
  purpleBlue1: "#FEF991",
  purpleBlue2: "#3A3820",
  purpleBlue3: "#FEF991",
  purpleBlue4: "#FEF991",
  purpleGray1: "#555555",
  purpleGray2: "#777777",
  purpleGray3: "#999999",
  lightPurple1: "#D5D5D5",
  lightPurple2: "#FEF991",
  darkPurple1: "#3A3A3C",
  darkPurple2: "#1C1C1E",
  lightText: "#F5F5F5",
  darkGray: "#121212",
  modalDark: "#1c1c1c",
  warningPink: "rgba(254, 152, 235, 0.2)",
  warningPinkStrong: "rgba(254, 152, 235, 0.4)",
  warningPinkBorder: "rgba(254, 152, 235, 0.16)",
} as const

const unique = {
  backgroundStart: "#1C1C1E",
  backgroundEnd: "#1C1C1E",

  // Switch/toggle states - yellow accent
  switchTrackOff: palette.purpleGray1,
  switchTrackOn: palette.primary500,
  switchThumb: palette.neutral100,
  switchThumbOn: palette.white,
  switchThumbOff: palette.lightPurple1,
  switchBorder: palette.transparent,

  // Slider states
  sliderThumb: palette.white,
  sliderTrackActive: palette.primary500,
  sliderTrackInactive: palette.neutral600,
} as const

const design = {
  ...getAllColors("dark mode"),
}

export const colors = {
  palette,

  // Text colors
  text: design.secondary_foreground,
  textDim: palette.neutral600,
  textAlt: palette.neutral200,

  // Backgrounds
  // background: palette.neutral100,
  modalOverlay: "rgba(0, 0, 0, 0.7)",

  // Borders
  // border: palette.primary200,
  separator: palette.neutral300,

  // Primary colors
  tint: palette.primary400,
  // tintInactive: palette.neutral300,
  buttonIconBackground: palette.darkPurple1, // Icon pill buttons - matches main branch

  // Error states
  error: palette.angry600,
  errorBackground: palette.angry100,
  success: palette.success500,
  warning: palette.accent300,

  // Common:
  // primary: palette.primary500,
  // secondary: palette.secondary300,
  // accent: palette.accent300,

  // Iconography
  icon: palette.neutral900,
  iconSecondary: palette.neutral500,

  // Status chips
  statusIcon: palette.lightPurple1,
  statusText: palette.neutral900,

  ...unique,

  ...design,

  // defined here so auto-complete works:
  primary: design.primary,
  primary_foreground: design.primary_foreground,

  ring: design.ring,

  input: design.input,
  border: design.border,

  secondary: design.secondary,
  secondary_foreground: design.secondary_foreground,

  muted: design.muted,
  muted_foreground: design.muted_foreground,

  accent: design.accent,
  accent_foreground: design.accent_foreground,

  destructive: design.destructive,
  destructive_foreground: design.destructive_foreground,

  background: design.background,
  foreground: design.foreground,

  card: design.card,
  card_foreground: design.card_foreground,

  popover: design.popover,
  popover_foreground: design.popover_foreground,

  chart_1: design.chart_1,
  chart_2: design.chart_2,
  chart_3: design.chart_3,
  chart_4: design.chart_4,
  chart_5: design.chart_5,

  sidebar: design.sidebar,
  sidebar_foreground: design.sidebar_foreground,

  sidebar_primary: design.sidebar_primary,
  sidebar_primary_foreground: design.sidebar_primary_foreground,

  sidebar_accent: design.sidebar_accent,
  sidebar_accent_foreground: design.sidebar_accent_foreground,

  sidebar_border: design.sidebar_border,
  sidebar_ring: design.sidebar_ring,
  background_color: design.background_color,
} as const
