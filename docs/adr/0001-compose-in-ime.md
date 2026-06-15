# 1. 以 Jetpack Compose 建構 IME 鍵盤 UI

Status: Accepted

## Context

LazyTyper 是一個 Android 自訂鍵盤,核心為 `InputMethodService`。鍵盤 UI 需要呈現
注音鍵盤、候選字列,後續還要加上**可點按的 emoji 面板**與語音輸入面板,介面會持
續變複雜且高度動態。

Android 原生的 `android.inputmethodservice.Keyboard` / `KeyboardView` 自 API 29 起
已 **deprecated**,且難以做出現代化、可捲動的 emoji grid。可選方案:

1. 自己用傳統 View / XML 刻鍵盤。
2. 用已 deprecated 的 `KeyboardView`。
3. 用 Jetpack Compose(`ComposeView` 掛進 IME)。

`InputMethodService` 不是 `Activity`,Compose 需要的 `ViewTreeLifecycleOwner`、
`ViewTreeViewModelStoreOwner`、`ViewTreeSavedStateRegistryOwner` 不會自動存在。

## Decision

採用 **Jetpack Compose**。在 `LazyTyperService` 自行實作三個 owner
(`LifecycleOwner` / `ViewModelStoreOwner` / `SavedStateRegistryOwner`),並在
`onCreateInputView()` 建立的 `ComposeView` 上以 `setViewTree*Owner` 注入。這是
FlorisBoard 等現代開源鍵盤採用的做法。

## Consequences

正面:
- emoji grid、候選列、語音面板都能用 `LazyVerticalGrid` / 宣告式 UI 快速開發。
- 與 deprecated API 脫鉤,長期可維護。

負面 / 取捨:
- 需手動維護 IME 內的 lifecycle plumbing,容易在生命週期事件(START/RESUME/PAUSE)
  上出錯;目前實作對 PAUSE/STOP 處理從簡,日後若有 IME 隱藏/旋轉問題需補齊。
- Compose 在 IME 視窗的首次組合會帶來啟動成本,極低階裝置可能感受到延遲。
- 團隊需熟悉 Compose,而非傳統 View 系統。
