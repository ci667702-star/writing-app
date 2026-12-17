package com.writingstudio.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 앱에서 쓰는 아이콘 모음.
 *
 * material-icons-extended 라이브러리 전체(수천 개)를 넣는 대신 실제로 쓰는 것만 경로 데이터로 둔다.
 * 디버그 APK 크기와 빌드 시간이 크게 줄어든다.
 * 경로 데이터 출처: Google Material Icons (Apache License 2.0).
 */
object AppIcons {
    val Add: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Add", false, "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2Z") }
    val MoreVert: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("MoreVert", false, "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2s-2,0.9 -2,2s0.9,2 2,2ZM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2ZM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2Z") }
    val Close: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Close", false, "M19,6.41L17.59,5L12,10.59L6.41,5L5,6.41L10.59,12L5,17.59L6.41,19L12,13.41L17.59,19L19,17.59L13.41,12Z") }
    val Edit: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Edit", false, "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25ZM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83l3.75,3.75l1.83,-1.83Z") }
    val DragHandle: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("DragHandle", false, "M20,9H4v2h16V9ZM4,15h16v-2H4V15Z") }
    val Check: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Check", false, "M9,16.17L4.83,12l-1.42,1.41L9,19L21,7l-1.41,-1.41Z") }
    val Title: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Title", false, "M5,4v3h5.5v12h3V7H19V4Z") }
    val TextFields: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("TextFields", false, "M2.5,4v3h5v12h3V7h5V4H2.5ZM21.5,9h-9v3h3v7h3v-7h3V9Z") }
    val Search: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Search", false, "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5C16,5.91 13.09,3 9.5,3S3,5.91 3,9.5S5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5ZM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5S14,7.01 14,9.5S11.99,14 9.5,14Z") }
    val Link: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Link", false, "M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4L11,7L7,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9L7,15.1c-1.71,0 -3.1,-1.39 -3.1,-3.1ZM8,13h8v-2L8,11v2ZM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4L13,17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5Z") }
    val KeyboardArrowUp: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("KeyboardArrowUp", false, "M7.41,15.41L12,10.83l4.59,4.58L18,14l-6,-6l-6,6Z") }
    val KeyboardArrowDown: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("KeyboardArrowDown", false, "M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6l-6,-6l1.41,-1.41Z") }
    val HorizontalRule: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("HorizontalRule", false, "!M4,11h16v2h-16Z") }
    val FormatStrikethrough: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatStrikethrough", false, "M10,19h4v-3h-4v3ZM5,4v3h5v3h4V7h5V4H5ZM3,14h18v-2H3v2Z") }
    val FormatQuote: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatQuote", false, "M6,17h3l2,-4L11,7L5,7v6h3ZM14,17h3l2,-4L19,7h-6v6h3Z") }
    val FormatListNumbered: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatListNumbered", false, "M2,17h2v0.5L3,17.5v1h1v0.5L2,19v1h3v-4L2,16v1ZM3,8h1L4,4L2,4v1h1v3ZM2,11h1.8L2,13.1v0.9h3v-1L3.2,13L5,10.9L5,10L2,10v1ZM7,5v2h14L21,5L7,5ZM7,19h14v-2L7,17v2ZM7,13h14v-2L7,11v2Z") }
    val FormatItalic: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatItalic", false, "M10,4v3h2.21l-3.42,8H6v3h8v-3h-2.21l3.42,-8H18V4Z") }
    val FormatBold: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatBold", false, "M15.6,10.79c0.97,-0.67 1.65,-1.77 1.65,-2.79c0,-2.26 -1.75,-4 -4,-4L7,4v14h7.04c2.09,0 3.71,-1.7 3.71,-3.79c0,-1.52 -0.86,-2.82 -2.15,-3.42ZM10,6.5h3c0.83,0 1.5,0.67 1.5,1.5s-0.67,1.5 -1.5,1.5h-3v-3ZM13.5,15.5L10,15.5v-3h3.5c0.83,0 1.5,0.67 1.5,1.5s-0.67,1.5 -1.5,1.5Z") }
    val Code: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Code", false, "M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6l6,6l1.4,-1.4ZM14.6,16.6l4.6,-4.6l-4.6,-4.6L16,6l6,6l-6,6l-1.4,-1.4Z") }
    val ArrowBack: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("ArrowBack", true, "M20,11H7.83l5.59,-5.59L12,4l-8,8l8,8l1.41,-1.41L7.83,13H20v-2Z") }
    val KeyboardArrowRight: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("KeyboardArrowRight", true, "M8.59,16.59L13.17,12L8.59,7.41L10,6l6,6l-6,6l-1.41,-1.41Z") }
    val KeyboardArrowLeft: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("KeyboardArrowLeft", true, "M15.41,16.59L10.83,12l4.58,-4.59L14,6l-6,6l6,6l1.41,-1.41Z") }
    val Undo: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Undo", true, "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88c3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8Z") }
    val Redo: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Redo", true, "M18.4,10.6C16.55,8.99 14.15,8 11.5,8c-4.65,0 -8.58,3.03 -9.96,7.22L3.9,16c1.05,-3.19 4.05,-5.5 7.6,-5.5c1.95,0 3.73,0.72 5.12,1.88L13,16h9V7l-3.6,3.6Z") }
    val FormatListBulleted: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("FormatListBulleted", true, "M4,10.5c-0.83,0 -1.5,0.67 -1.5,1.5s0.67,1.5 1.5,1.5s1.5,-0.67 1.5,-1.5s-0.67,-1.5 -1.5,-1.5ZM4,4.5c-0.83,0 -1.5,0.67 -1.5,1.5S3.17,7.5 4,7.5S5.5,6.83 5.5,6S4.83,4.5 4,4.5ZM4,16.5c-0.83,0 -1.5,0.68 -1.5,1.5s0.68,1.5 1.5,1.5s1.5,-0.68 1.5,-1.5s-0.67,-1.5 -1.5,-1.5ZM7,19h14v-2L7,17v2ZM7,13h14v-2L7,11v2ZM7,5v2h14L21,5L7,5Z") }
    val HistoryEdu: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("HistoryEdu", false, "M9,4v1.38c-0.83,-0.33 -1.72,-0.5 -2.61,-0.5c-1.79,0 -3.58,0.68 -4.95,2.05l3.33,3.33h1.11v1.11c0.86,0.86 1.98,1.31 3.11,1.36V15H6v3c0,1.1 0.9,2 2,2h10c1.66,0 3,-1.34 3,-3V4H9ZM7.89,10.41V8.26H5.61L4.57,7.22C5.14,7 5.76,6.88 6.39,6.88c1.34,0 2.59,0.52 3.54,1.46l1.41,1.41l-0.2,0.2c-0.51,0.51 -1.19,0.8 -1.92,0.8C8.75,10.75 8.29,10.63 7.89,10.41ZM19,17c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1v-2h-6v-2.59c0.57,-0.23 1.1,-0.57 1.56,-1.03l0.2,-0.2L15.59,14H17v-1.41l-6,-5.97V6h8V17Z") }
    val EditNote: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("EditNote", false, "M3,10h11v2H3V10ZM3,8h11V6H3V8ZM3,16h7v-2H3V16ZM18.01,12.87l0.71,-0.71c0.39,-0.39 1.02,-0.39 1.41,0l0.71,0.71c0.39,0.39 0.39,1.02 0,1.41l-0.71,0.71L18.01,12.87ZM17.3,13.58l-5.3,5.3V21h2.12l5.3,-5.3L17.3,13.58Z") }
    val BarChart: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("BarChart", false, "M4,9h4v11h-4Z", "M16,13h4v7h-4Z", "M10,4h4v16h-4Z") }
    val WarningAmber: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("WarningAmber", false, "M12,5.99L19.53,19L4.47,19L12,5.99M12,2L1,21h22L12,2ZM13,16h-2v2h2v-2ZM13,10h-2v4h2v-4Z") }
    val Visibility: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Visibility", false, "M12,6c3.79,0 7.17,2.13 8.82,5.5C19.17,14.87 15.79,17 12,17s-7.17,-2.13 -8.82,-5.5C4.83,8.13 8.21,6 12,6m0,-2C7,4 2.73,7.11 1,11.5C2.73,15.89 7,19 12,19s9.27,-3.11 11,-7.5C21.27,7.11 17,4 12,4ZM12,9c1.38,0 2.5,1.12 2.5,2.5S13.38,14 12,14s-2.5,-1.12 -2.5,-2.5S10.62,9 12,9m0,-2c-2.48,0 -4.5,2.02 -4.5,4.5S9.52,16 12,16s4.5,-2.02 4.5,-4.5S14.48,7 12,7Z") }
    val Settings: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Settings", false, "M19.43,12.98c0.04,-0.32 0.07,-0.64 0.07,-0.98c0,-0.34 -0.03,-0.66 -0.07,-0.98l2.11,-1.65c0.19,-0.15 0.24,-0.42 0.12,-0.64l-2,-3.46c-0.09,-0.16 -0.26,-0.25 -0.44,-0.25c-0.06,0 -0.12,0.01 -0.17,0.03l-2.49,1c-0.52,-0.4 -1.08,-0.73 -1.69,-0.98l-0.38,-2.65C14.46,2.18 14.25,2 14,2h-4c-0.25,0 -0.46,0.18 -0.49,0.42l-0.38,2.65c-0.61,0.25 -1.17,0.59 -1.69,0.98l-2.49,-1c-0.06,-0.02 -0.12,-0.03 -0.18,-0.03c-0.17,0 -0.34,0.09 -0.43,0.25l-2,3.46c-0.13,0.22 -0.07,0.49 0.12,0.64l2.11,1.65c-0.04,0.32 -0.07,0.65 -0.07,0.98c0,0.33 0.03,0.66 0.07,0.98l-2.11,1.65c-0.19,0.15 -0.24,0.42 -0.12,0.64l2,3.46c0.09,0.16 0.26,0.25 0.44,0.25c0.06,0 0.12,-0.01 0.17,-0.03l2.49,-1c0.52,0.4 1.08,0.73 1.69,0.98l0.38,2.65c0.03,0.24 0.24,0.42 0.49,0.42h4c0.25,0 0.46,-0.18 0.49,-0.42l0.38,-2.65c0.61,-0.25 1.17,-0.59 1.69,-0.98l2.49,1c0.06,0.02 0.12,0.03 0.18,0.03c0.17,0 0.34,-0.09 0.43,-0.25l2,-3.46c0.12,-0.22 0.07,-0.49 -0.12,-0.64l-2.11,-1.65ZM17.45,11.27c0.04,0.31 0.05,0.52 0.05,0.73c0,0.21 -0.02,0.43 -0.05,0.73l-0.14,1.13l0.89,0.7l1.08,0.84l-0.7,1.21l-1.27,-0.51l-1.04,-0.42l-0.9,0.68c-0.43,0.32 -0.84,0.56 -1.25,0.73l-1.06,0.43l-0.16,1.13l-0.2,1.35h-1.4l-0.19,-1.35l-0.16,-1.13l-1.06,-0.43c-0.43,-0.18 -0.83,-0.41 -1.23,-0.71l-0.91,-0.7l-1.06,0.43l-1.27,0.51l-0.7,-1.21l1.08,-0.84l0.89,-0.7l-0.14,-1.13c-0.03,-0.31 -0.05,-0.54 -0.05,-0.74s0.02,-0.43 0.05,-0.73l0.14,-1.13l-0.89,-0.7l-1.08,-0.84l0.7,-1.21l1.27,0.51l1.04,0.42l0.9,-0.68c0.43,-0.32 0.84,-0.56 1.25,-0.73l1.06,-0.43l0.16,-1.13l0.2,-1.35h1.39l0.19,1.35l0.16,1.13l1.06,0.43c0.43,0.18 0.83,0.41 1.23,0.71l0.91,0.7l1.06,-0.43l1.27,-0.51l0.7,1.21l-1.07,0.85l-0.89,0.7l0.14,1.13ZM12,8c-2.21,0 -4,1.79 -4,4s1.79,4 4,4s4,-1.79 4,-4s-1.79,-4 -4,-4ZM12,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2s2,0.9 2,2s-0.9,2 -2,2Z") }
    val PictureAsPdf: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("PictureAsPdf", false, "M20,2L8,2c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L22,4c0,-1.1 -0.9,-2 -2,-2ZM20,16L8,16L8,4h12v12ZM4,6L2,6v14c0,1.1 0.9,2 2,2h14v-2L4,20L4,6ZM16,12L16,9c0,-0.55 -0.45,-1 -1,-1h-2v5h2c0.55,0 1,-0.45 1,-1ZM14,9h1v3h-1L14,9ZM18,11h1v-1h-1L18,9h1L19,8h-2v5h1ZM10,11h1c0.55,0 1,-0.45 1,-1L12,9c0,-0.55 -0.45,-1 -1,-1L9,8v5h1v-2ZM10,9h1v1h-1L10,9Z") }
    val PhotoLibrary: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("PhotoLibrary", false, "M20,4v12L8,16L8,4h12m0,-2L8,2c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L22,4c0,-1.1 -0.9,-2 -2,-2ZM11.5,11.67l1.69,2.26l2.48,-3.1L19,15L9,15ZM2,6v14c0,1.1 0.9,2 2,2h14v-2L4,20L4,6L2,6Z") }
    val Image: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Image", false, "M19,5v14L5,19L5,5h14m0,-2L5,3c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2L21,5c0,-1.1 -0.9,-2 -2,-2ZM14.14,11.86l-3,3.87L9,13.14L6,17h12l-3.86,-5.14Z") }
    val History: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("History", false, "M13,3c-4.97,0 -9,4.03 -9,9L1,12l3.89,3.89l0.07,0.14L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7s-3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9ZM12,8v5l4.25,2.52l0.77,-1.28l-3.52,-2.09L13.5,8Z") }
    val GridView: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("GridView", false, "M3,3v8h8V3H3ZM9,9H5V5h4V9ZM3,13v8h8v-8H3ZM9,19H5v-4h4V19ZM13,3v8h8V3H13ZM19,9h-4V5h4V9ZM13,13v8h8v-8H13ZM19,19h-4v-4h4V19Z") }
    val CheckCircle: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("CheckCircle", false, "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2ZM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8s8,3.59 8,8s-3.59,8 -8,8ZM16.59,7.58L10,14.17l-2.59,-2.58L6,13l4,4l8,-8Z") }
    val ViewList: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("ViewList", true, "M3,5v14h18V5H3ZM7,7v2H5V7H7ZM5,13v-2h2v2H5ZM5,15h2v2H5V15ZM19,17H9v-2h10V17ZM19,13H9v-2h10V13ZM19,9H9V7h10V9Z") }
    val MenuBook: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("MenuBook", true, "M21,5c-1.11,-0.35 -2.33,-0.5 -3.5,-0.5c-1.95,0 -4.05,0.4 -5.5,1.5c-1.45,-1.1 -3.55,-1.5 -5.5,-1.5S2.45,4.9 1,6v14.65c0,0.25 0.25,0.5 0.5,0.5c0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20c1.95,0 4.05,0.4 5.5,1.5c1.35,-0.85 3.8,-1.5 5.5,-1.5c1.65,0 3.35,0.3 4.75,1.05c0.1,0.05 0.15,0.05 0.25,0.05c0.25,0 0.5,-0.25 0.5,-0.5V6C22.4,5.55 21.75,5.25 21,5ZM21,18.5c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5c-1.7,0 -4.15,0.65 -5.5,1.5V8c1.35,-0.85 3.8,-1.5 5.5,-1.5c1.2,0 2.4,0.15 3.5,0.5V18.5Z", "M17.5,10.5c0.88,0 1.73,0.09 2.5,0.26V9.24C19.21,9.09 18.36,9 17.5,9c-1.7,0 -3.24,0.29 -4.5,0.83v1.66C14.13,10.85 15.7,10.5 17.5,10.5Z", "M13,12.49v1.66c1.13,-0.64 2.7,-0.99 4.5,-0.99c0.88,0 1.73,0.09 2.5,0.26V11.9c-0.79,-0.15 -1.64,-0.24 -2.5,-0.24C15.8,11.66 14.26,11.96 13,12.49Z", "M17.5,14.33c-1.7,0 -3.24,0.29 -4.5,0.83v1.66c1.13,-0.64 2.7,-0.99 4.5,-0.99c0.88,0 1.73,0.09 2.5,0.26v-1.52C19.21,14.41 18.36,14.33 17.5,14.33Z") }
    val HelpOutline: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("HelpOutline", true, "M11,18h2v-2h-2v2ZM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2ZM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8s8,3.59 8,8s-3.59,8 -8,8ZM12,6c-2.21,0 -4,1.79 -4,4h2c0,-1.1 0.9,-2 2,-2s2,0.9 2,2c0,2 -3,1.75 -3,5h2c0,-2.25 3,-2.5 3,-5c0,-2.21 -1.79,-4 -4,-4Z") }
    val Menu: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Menu", false, "M3,18h18v-2L3,16v2ZM3,13h18v-2L3,11v2ZM3,6v2h18L21,6L3,6Z") }
    val Delete: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Delete", false, "M16,9v10H8V9h8m-1.5,-6h-5l-1,1H5v2h14V4h-3.5l-1,-1ZM18,7H6v12c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7Z") }
    val DeleteForever: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("DeleteForever", false, "M14.12,10.47L12,12.59l-2.13,-2.12l-1.41,1.41L10.59,14l-2.12,2.12l1.41,1.41L12,15.41l2.12,2.12l1.41,-1.41L13.41,14l2.12,-2.12ZM15.5,4l-1,-1h-5l-1,1H5v2h14V4ZM6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12ZM8,9h8v10H8V9Z") }
    val Restore: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Restore", false, "M13,3c-4.97,0 -9,4.03 -9,9L1,12l4,3.99L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7s-3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9ZM12,8v5l4.25,2.52l0.77,-1.28l-3.52,-2.09L13.5,8Z") }
    val Backup: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Backup", false, "M19.35,10.04C18.67,6.59 15.64,4 12,4C9.11,4 6.6,5.64 5.35,8.04C2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5c0,-2.64 -2.05,-4.78 -4.65,-4.96ZM19,18H6c-2.21,0 -4,-1.79 -4,-4c0,-2.05 1.53,-3.76 3.56,-3.97l1.07,-0.11l0.5,-0.95C8.08,7.14 9.94,6 12,6c2.62,0 4.88,1.86 5.39,4.43l0.3,1.5l1.53,0.11c1.56,0.1 2.78,1.41 2.78,2.96c0,1.65 -1.35,3 -3,3ZM8,13h2.55v3h2.9v-3H16l-4,-4Z") }
    val RestorePage: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("RestorePage", false, "M14,2L6,2c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2L18,22c1.1,0 2,-0.9 2,-2L20,8l-6,-6ZM18,20L6,20L6,4h7.17L18,8.83L18,20ZM8.45,10.57L7.28,9.4L7.28,13h3.6l-1.44,-1.44c0.52,-1.01 1.58,-1.71 2.79,-1.71c1.74,0 3.15,1.41 3.15,3.15s-1.41,3.15 -3.15,3.15c-1.07,0 -2.02,-0.54 -2.58,-1.35L8.1,14.8c0.69,1.58 2.28,2.7 4.12,2.7c2.48,0 4.5,-2.02 4.5,-4.5s-2.02,-4.5 -4.5,-4.5c-1.59,0 -2.97,0.83 -3.77,2.07Z") }
    val VerticalAlignTop: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("VerticalAlignTop", false, "M8,11h3v10h2V11h3l-4,-4l-4,4ZM4,3v2h16V3H4Z") }
    val VerticalAlignBottom: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("VerticalAlignBottom", false, "M16,13h-3V3h-2v10H8l4,4l4,-4ZM4,19v2h16v-2H4Z") }
    val Info: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon("Info", false, "M11,7h2v2h-2ZM11,11h2v6h-2ZM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2ZM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8s8,3.59 8,8s-3.59,8 -8,8Z") }
}

/** 경로 문자열 앞의 '!' 는 EvenOdd 채우기 규칙 */
private fun icon(name: String, autoMirror: Boolean, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply {
        for (path in paths) {
            val evenOdd = path.startsWith('!')
            addPath(
                pathData = addPathNodes(if (evenOdd) path.substring(1) else path),
                pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                fill = SolidColor(Color.Black),
            )
        }
    }.build()
