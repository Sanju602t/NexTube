package com.phantom.tube.core.theme

import androidx.compose.ui.graphics.Color

// All tokens below are getters over PhantomThemeState.palette, so they follow the
// active ThemeMode (Dark / Day / YouTube) and recompose when the mode changes.

@Suppress("UNUSED_VALUE")
private val palette: PhantomPalette
    get() = PhantomThemeState.palette

// Canvas & accents
val YouTubeDark: Color get() = palette.canvas
val YouTubeSurface: Color get() = palette.surface
val YouTubeSurfaceLight: Color get() = palette.surfaceAlt
val YouTubeRed: Color get() = palette.accent
val SubscribeBg: Color get() = palette.subscribeBg
val SubscribeText: Color get() = palette.subscribeText
val SubscribeActiveBg: Color get() = palette.subscribeActiveBg
val SubscribeActiveText: Color get() = palette.subscribeActiveText
val YouTubeDarkRed: Color get() = palette.accentDeep
val YouTubeDivider: Color get() = palette.border

// Backward compatible aliases
val ObsidianDark: Color get() = YouTubeDark
val ObsidianSurface: Color get() = YouTubeSurface
val ObsidianSurfaceLight: Color get() = YouTubeSurfaceLight

// Status Bar Palette
val SystemStatusBarColor: Color get() = palette.statusBar
val TopBarBackground: Color get() = SystemStatusBarColor
val StatusBarBezelBorderEdge: Color get() = palette.ink(0.14f)
val StatusBarBezelBorderCenter: Color get() = palette.ink(0.07f)

// Bubble Dock Palette
val BubbleDockBg: Color get() = palette.dockBg
val BubbleDockBgBottom: Color get() = palette.dockBgBottom
val BubbleDockBorder: Color get() = palette.border
val BubbleDockTopHighlight: Color get() = palette.ink(0.26f)
val BubbleDockEdgeHighlight: Color get() = palette.ink(0.10f)
val BubbleDockBottomRim: Color get() = palette.ink(0.05f)
val BubbleDockInnerSheen: Color get() = palette.ink(0.086f)
val BubbleDockAmbientShadow: Color get() = palette.dockShadow
val BubbleDockActive: Color get() = palette.dockActive
val BubblePillGlassTop: Color get() = palette.ink(0.21f)
val BubblePillGlassBottom: Color get() = palette.ink(0.086f)
val BubblePillGlassBorderTop: Color get() = palette.ink(0.30f)
val BubblePillGlassBorderBottom: Color get() = palette.ink(0.08f)

// Translucent Glass Sheet & Miniplayer Palette
val GlassSheetBgTop: Color get() = palette.sheetBgTop
val GlassSheetBgBottom: Color get() = palette.sheetBgBottom
val GlassSheetTopRim: Color get() = palette.ink(0.23f)
val GlassSheetEdgeRim: Color get() = palette.ink(0.086f)
val GlassSheetBottomRim: Color get() = palette.ink(0.04f)
val GlassSheetInnerSheen: Color get() = palette.ink(0.075f)
val GlassSheetScrim: Color get() = palette.sheetScrim
val GlassHandleColor: Color get() = palette.ink(0.30f)

// Clean surface tokens
val GlassSurface: Color get() = palette.mutedControl
val GlassSurfaceDark: Color get() = palette.surfaceDeep
val GlassSurfacePressed: Color get() = palette.pillActive
val GlassBorderLight: Color get() = palette.border
val GlassBorderDim: Color get() = palette.borderSoft
val GlassBorderRefractCyan: Color get() = palette.border
val GlassBorderRefractViolet: Color get() = palette.border

// Standard Card Tokens
val CardBackground: Color get() = palette.card
val CardBorder: Color get() = palette.border
val CardBackgroundAlt: Color get() = palette.cardAlt

// Accent tokens
val NeonCyan: Color get() = palette.textPrimary
val NeonViolet: Color get() = palette.surfaceAlt
val NeonPurple: Color get() = palette.surfaceAlt
val NeonPink: Color get() = palette.accent
val NeonAmber: Color get() = palette.amber

// Text Colors
val TextPrimary: Color get() = palette.textPrimary
val TextSecondary: Color get() = palette.textSecondary
val TextMuted: Color get() = palette.textMuted
val TextAccent: Color get() = palette.textPrimary
val TextLink: Color get() = palette.oneTapLink

// Semantic Component & Scrim Tokens
val MediaPlaceholderBg: Color get() = palette.placeholder
val MiniMediaPlaceholderBg: Color get() = palette.placeholder
val AvatarPlaceholderBg: Color get() = palette.mutedControl
val ControlSurfaceMuted: Color get() = palette.mutedControl
val ControlBorderSubtle: Color get() = palette.ink(0.14f)
val MenuSurfaceDark: Color get() = palette.menuSurface
val MenuBorderSubtle: Color get() = palette.ink(0.13f)
val PillSurfaceActive: Color get() = palette.pillActive
val PillBorderSubtle: Color get() = palette.pillBorder
val OverlayBadgeScrim: Color get() = Color(0xCC000000)
val OverlayControlScrim: Color get() = Color(0xB3000000)
val OverlayTrackSubtle: Color get() = Color(0x44FFFFFF)
val OverlayButtonTint: Color get() = Color(0x1AFFFFFF)
val IconBtnBgPressed: Color get() = palette.ink(0.20f)
val IconBtnBgDefault: Color get() = palette.ink(0.06f)
val ShimmerBase: Color get() = palette.shimmerBase
val ShimmerHighlight: Color get() = palette.shimmerHighlight
val OfflineNoticeBg: Color get() = palette.noticeBg
val OfflineNoticeBorder: Color get() = Color(0x66FF5252)
val OfflineNoticeIcon: Color get() = Color(0xFFFF5252)
val ChapterActiveBg: Color get() = Color(0xFF0A78D2)
val ChapterInactiveBg: Color get() = palette.mutedControl
val VerifiedBadgeTint: Color get() = palette.textSecondary
val ChipSelectedSurface: Color get() = palette.chipActiveBg
val ChipTextSelected: Color get() = palette.chipActiveText
val ChipTextDefault: Color get() = palette.chipText
val AudioOnlyBackdrop: Color get() = Color(0xFF07070A)
// Player chrome. The video viewport is always dark, so these tokens never follow ThemeMode.
val PlayerChromeIcon: Color get() = Color(0xFFFFFFFF)
val PlayerChromeIconDisabled: Color get() = Color(0x59FFFFFF)
val PlayerChromeText: Color get() = Color(0xFFFFFFFF)
val PlayerChromeGlassBgTop: Color get() = Color(0xE61C1C20)
val PlayerChromeGlassBgBottom: Color get() = Color(0xF2121215)
val PlayerChromeGlassBorder: Color get() = Color(0x33FFFFFF)
val PlayerChromeSolidSurface: Color get() = Color(0xF0141417)

val PlayerOverlayControlBg: Color get() = Color(0x44272727)
val PlayerOverlayControlActiveBg: Color get() = Color(0x33E53935)
val PlayerOverlayZoomActiveBg: Color get() = Color(0x38FFFFFF)
val PlayerOverlayControlBorder: Color get() = Color(0x33FFFFFF)
val PlayerSeekRippleScrim: Color get() = Color(0x66000000)
val PlayerErrorSurface: Color get() = palette.errorSurface
val ActionActiveGreen: Color get() = Color(0xFF4CAF50)
val DownloadActiveRowBg: Color get() = palette.downloadRowBg
val DialogChangelogSurface: Color get() = palette.dialogSurface
val ProgressTrackDark: Color get() = palette.progressTrack

// Hairline border used by phantomSurface()
val HairlineBorder: Color get() = palette.ink(0.12f)

// Phantom Brand Mark & Luminous Wordmark Palette
// The mark badge stays dark glass in every mode; only the wordmark follows the mode.
val BrandMarkBgTop: Color = Color(0xFF1E1E24)
val BrandMarkBgBottom: Color = Color(0xFF0E0E12)
val BrandMarkGlassSheen: Color = Color(0x2EFFFFFF)
val BrandMarkRimTop: Color = Color(0xB8FFFFFF)
val BrandMarkRimMid: Color = Color(0x38D6DCE8)
val BrandMarkRimCrimson: Color = Color(0x40E53935)
val BrandMarkAmbientWhite: Color = Color(0x28FFFFFF)
val BrandMarkAmbientCrimson: Color = Color(0x12E53935)
val BrandMarkGhostFill: Color = Color(0x22E53935)
val BrandMarkFillTop: Color = Color(0xFFFFFFFF)
val BrandMarkFillMid: Color = Color(0xFFDDE2EE)
val BrandMarkFillBottom: Color = Color(0xFF9EA6B8)
val BrandMarkInnerRim: Color = Color(0xD9FFFFFF)
val BrandTextFillTop: Color get() = palette.brandTextTop
val BrandTextFillMid: Color get() = palette.brandTextMid
val BrandTextFillBottom: Color get() = palette.brandTextBottom
val BrandTextSheenPeak: Color get() = palette.ink(1f)
val BrandTextRimBright: Color get() = palette.ink(0.80f)
val BrandTextRimSoft: Color get() = palette.ink(0.22f)
val BrandTextGlowOuter: Color get() = palette.ink(0.44f)
val BrandTextGlowInner: Color get() = palette.ink(0.22f)
val BrandTextGlowCrimson: Color = Color(0x1FE53935)
