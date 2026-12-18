/*
 * Copyright 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.legado.app.ui.widget.pullrefresh

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollSource.Companion.Drag
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * A nested scroll modifier that provides scroll events to [state].
 *
 * Note that this modifier must be added above a scrolling container, such as a lazy column, in
 * order to receive scroll events.
 *
 * @param state The [PullRefreshState] associated with this pull-to-refresh component.
 * The state will be updated by this modifier.
 * @param enabled If not enabled, all scroll delta and fling velocity will be ignored.
 * @param inverse If true, then this will be instead activated from the bottom of a scrollable
 * container instead of the top. **NOTE:** Overscroll **MUST** be disabled on the scrollable
 * container for this to work.
 */
// TODO(b/244423199): Move pullRefresh into its own material library similar to material-ripple.
fun Modifier.pullRefresh(
    state: PullRefreshState,
    enabled: Boolean = true,
    inverse: Boolean = false,
): Modifier = Modifier.pullRefresh(state::onPull, state::onRelease, enabled, inverse)

/**
 * A nested scroll modifier that provides [onPull] and [onRelease] callbacks to aid building custom
 * pull refresh components.
 *
 * Note that this modifier must be added above a scrolling container, such as a lazy column, in
 * order to receive scroll events.
 *
 * **前提：滚动容器自身不能带 overscroll（拉伸/glow），否则下拉位移会被它先吃掉
 * （`scrollBy` 内部就喂给了 effect，`available` 传到 `onPostScroll` 时已经是 0）。**
 * 关掉的方式只有一个：在滚动容器**外面**包
 * `CompositionLocalProvider(LocalOverscrollFactory provides null)`。
 *
 * **不要**给 `LazyColumn` / `LazyVerticalGrid` / `Pager` 传
 * `overscrollEffect = null` 来试图关掉——foundation 1.12 里这参数是反效果：
 * `ScrollableAreaNode.update` 的语义是
 * `useLocalOverscrollFactory = (overscrollEffect == null)`，传 `null` 等于
 * 「改用 `LocalOverscrollFactory`」，照样拿平台拉伸效果（就是那条半径≈屏宽的圆弧）。
 * 官方 KDoc 早年的 `LocalOverscrollConfiguration provides null` 是旧 API，
 * 新 API 就是 `LocalOverscrollFactory provides null`，语义与旧版一致、确实有效。
 * 本工程见 `BookshelfScreen`（整页 provide）。
 *
 * @param onPull Callback for dispatching vertical scroll delta, takes float pullDelta as argument.
 * Positive delta (pulling down) is dispatched only if the child does not consume it (i.e. pulling
 * down despite being at the top of a scrollable component), whereas negative delta (swiping up) is
 * dispatched first (in case it is needed to push the indicator back up), and then the unconsumed
 * delta is passed on to the child. The callback returns how much delta was consumed.
 * @param onRelease Callback for when drag is released, takes float flingVelocity as argument.
 * The callback returns how much velocity was consumed - in most cases this should only consume
 * velocity if pull refresh has been dragged already and the velocity is positive (the fling is
 * downwards), as an upwards fling should typically still scroll a scrollable component beneath the
 * pullRefresh. This is invoked before any remaining velocity is passed to the child.
 * @param enabled If not enabled, all scroll delta and fling velocity will be ignored and neither
 * [onPull] nor [onRelease] will be invoked.
 * @param inverse If true, then this will be instead activated from the bottom of a scrollable
 * container instead of the top.
 */
fun Modifier.pullRefresh(
    onPull: (pullDelta: Float) -> Float,
    onRelease: suspend (flingVelocity: Float) -> Float,
    enabled: Boolean = true,
    inverse: Boolean = false,
): Modifier = Modifier.nestedScroll(
    PullRefreshNestedScrollConnection(onPull, onRelease, enabled, inverse),
)

private class PullRefreshNestedScrollConnection(
    private val onPull: (pullDelta: Float) -> Float,
    private val onRelease: suspend (flingVelocity: Float) -> Float,
    private val enabled: Boolean,
    private val inverse: Boolean,
) : NestedScrollConnection {

    /**
     * 只在 `onPostScroll` 里消费——这是链路末端（`dispatchPreScroll` → 子节点消费
     * → `dispatchPostScroll` → 容器的 overscroll），所以**容器必须没有 overscroll effect**：
     * 只要它有，`scrollBy` 内部就会先把下拉位移喂给 effect，`available` 传到这儿已经变成 0，
     * 表现就是"只有拉伸、没有指示器"。
     *
     * 关掉 effect 只能用上层 `LocalOverscrollFactory provides null`；给容器传
     * `overscrollEffect = null` 在 1.12 是反效果（含义是"改用局部"），详见文件头说明。
     * 早前试过在 `onPreScroll` 里抢位移来绕过 overscroll —— 不可靠：那要求调用方回抛
     * "列表是否已到顶"，而且位移在 `singleAxisOffset` 之后才进 `applyToScroll`，
     * 抢不到，也不需要这层补丁了。
     */
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = when {
        !enabled -> Offset.Zero
        !inverse && source == Drag && available.y > 0 -> Offset(0f, onPull(available.y)) // Pulling down
        inverse && source == Drag && available.y < 0 -> Offset(0f, onPull(-available.y)) // Pulling up when inverse
        else -> Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity = Velocity(0f, onRelease(available.y))
}
