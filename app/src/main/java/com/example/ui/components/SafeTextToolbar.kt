package com.example.ui.components

import android.graphics.Rect as AndroidRect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import kotlin.math.roundToInt

/**
 * Guarded Android TextToolbar that prevents duplicate ActionMode.finish() calls
 * and orphaned FloatingActionMode teardown during window/dialog/focus transitions.
 */
class SafeTextToolbar(private val view: View) : TextToolbar {
  private var actionMode: ActionMode? = null
  private var actionModeDestroyed = true
  private var currentRect: Rect = Rect.Zero
  private var onCopyRequested: (() -> Unit)? = null
  private var onPasteRequested: (() -> Unit)? = null
  private var onCutRequested: (() -> Unit)? = null
  private var onSelectAllRequested: (() -> Unit)? = null

  override var status: TextToolbarStatus = TextToolbarStatus.Hidden
    private set

  private val callback =
    object : ActionMode.Callback2() {
      override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (mode == null || menu == null) return false
        actionModeDestroyed = false
        populateMenu(menu)
        return true
      }

      override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (mode == null || menu == null) return false
        menu.clear()
        populateMenu(menu)
        return true
      }

      override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
        val id = item?.itemId ?: return false
        when (id) {
          MENU_ITEM_COPY -> {
            onCopyRequested?.invoke()
            hide()
          }
          MENU_ITEM_PASTE -> {
            onPasteRequested?.invoke()
            hide()
          }
          MENU_ITEM_CUT -> {
            onCutRequested?.invoke()
            hide()
          }
          MENU_ITEM_SELECT_ALL -> {
            onSelectAllRequested?.invoke()
          }
          else -> return false
        }
        return true
      }

      override fun onDestroyActionMode(mode: ActionMode?) {
        actionModeDestroyed = true
        if (actionMode === mode) {
          actionMode = null
        }
        status = TextToolbarStatus.Hidden
      }

      override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: AndroidRect?) {
        outRect?.set(
          currentRect.left.roundToInt(),
          currentRect.top.roundToInt(),
          currentRect.right.roundToInt(),
          currentRect.bottom.roundToInt(),
        )
      }
    }

  private fun populateMenu(menu: Menu) {
    if (onCopyRequested != null) {
      menu
        .add(Menu.NONE, MENU_ITEM_COPY, 0, android.R.string.copy)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onPasteRequested != null) {
      menu
        .add(Menu.NONE, MENU_ITEM_PASTE, 1, android.R.string.paste)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onCutRequested != null) {
      menu
        .add(Menu.NONE, MENU_ITEM_CUT, 2, android.R.string.cut)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onSelectAllRequested != null) {
      menu
        .add(Menu.NONE, MENU_ITEM_SELECT_ALL, 3, android.R.string.selectAll)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
  }

  override fun showMenu(
    rect: Rect,
    onCopyRequested: (() -> Unit)?,
    onPasteRequested: (() -> Unit)?,
    onCutRequested: (() -> Unit)?,
    onSelectAllRequested: (() -> Unit)?,
  ) {
    currentRect = rect
    this.onCopyRequested = onCopyRequested
    this.onPasteRequested = onPasteRequested
    this.onCutRequested = onCutRequested
    this.onSelectAllRequested = onSelectAllRequested

    if (!view.isAttachedToWindow || view.windowToken == null) {
      status = TextToolbarStatus.Hidden
      return
    }

    val current = actionMode
    if (current == null || actionModeDestroyed) {
      status = TextToolbarStatus.Shown
      actionModeDestroyed = false
      val started = runCatching { view.startActionMode(callback, ActionMode.TYPE_FLOATING) }.getOrNull()
      if (started == null) {
        status = TextToolbarStatus.Hidden
        actionModeDestroyed = true
        actionMode = null
      } else {
        actionMode = started
      }
    } else {
      status = TextToolbarStatus.Shown
      runCatching {
        current.invalidate()
        current.invalidateContentRect()
      }
    }
  }

  override fun hide() {
    status = TextToolbarStatus.Hidden
    val mode = actionMode
    actionMode = null
    if (mode != null && !actionModeDestroyed && view.isAttachedToWindow && view.windowToken != null) {
      actionModeDestroyed = true
      runCatching { mode.finish() }
    } else {
      actionModeDestroyed = true
    }
  }

  fun markDetached() {
    status = TextToolbarStatus.Hidden
    actionMode = null
    actionModeDestroyed = true
  }

  private companion object {
    const val MENU_ITEM_COPY = 0
    const val MENU_ITEM_PASTE = 1
    const val MENU_ITEM_CUT = 2
    const val MENU_ITEM_SELECT_ALL = 3
  }
}

@Composable
fun ProvideSafeTextToolbar(content: @Composable () -> Unit) {
  val view = LocalView.current
  val safeToolbar = remember(view) { SafeTextToolbar(view) }
  DisposableEffect(view, safeToolbar) {
    val attachListener =
      object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit

        override fun onViewDetachedFromWindow(v: View) {
          safeToolbar.markDetached()
        }
      }
    val focusListener =
      ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        if (!hasFocus) {
          safeToolbar.hide()
        }
      }
    view.addOnAttachStateChangeListener(attachListener)
    view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
    onDispose {
      safeToolbar.hide()
      if (view.viewTreeObserver.isAlive) {
        view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
      }
      view.removeOnAttachStateChangeListener(attachListener)
    }
  }
  CompositionLocalProvider(LocalTextToolbar provides safeToolbar, content = content)
}

@Composable
fun rememberClearInputOverlays(): () -> Unit {
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  return remember(focusManager, keyboardController, textToolbar) {
    {
      if (textToolbar.status == TextToolbarStatus.Shown) {
        textToolbar.hide()
      }
      focusManager.clearFocus(force = true)
      keyboardController?.hide()
    }
  }
}
