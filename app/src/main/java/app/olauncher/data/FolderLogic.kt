package app.olauncher.data

import android.graphics.Color

/**
 * Pure home-folder logic, extracted from HomeFragment so it can be unit
 * tested on the JVM. Behavior must stay identical to the inline code it
 * replaced.
 */

/** Icon size in dp for folder / phone / message icons. Small is the original 28dp. */
fun iconSizeDpFor(iconSize: Int): Int = when (iconSize) {
    Constants.IconSize.MEDIUM -> 36
    Constants.IconSize.LARGE -> 44
    else -> 28
}

/** Tint color for folder / phone / message icons. */
fun iconColorArgbFor(iconColor: Int): Int =
    if (iconColor == Constants.IconColor.BLACK) Color.BLACK else Color.WHITE

/**
 * Whether a long-press drag should start reordering. With a single folder
 * there is nothing to reorder: dragging it is a harmless no-op (this guard
 * is the fix for the single-folder drag crash).
 */
fun shouldStartFolderDrag(childCount: Int, movedBeyondTouchSlop: Boolean): Boolean =
    movedBeyondTouchSlop && childCount > 1

/**
 * Insertion index for a dragged folder: how many sibling centers the dragged
 * center has passed, clamped to the row bounds.
 */
fun folderDragTargetIndex(
    draggedCenterX: Float,
    siblingCentersX: List<Float>,
    childCount: Int,
): Int {
    if (childCount <= 0) return -1
    var targetIndex = 0
    for (centerX in siblingCentersX) {
        if (draggedCenterX > centerX) targetIndex++
    }
    return targetIndex.coerceIn(0, childCount - 1)
}

/**
 * Moves the item at [fromIndex] to [targetIndex] (clamped to bounds).
 * Returns false without changing the list when the move is a no-op or the
 * indices are invalid (e.g. a single-item list dragged either way).
 */
fun <T> MutableList<T>.moveItem(fromIndex: Int, targetIndex: Int): Boolean {
    if (size <= 1) return false
    if (fromIndex !in indices) return false
    val target = targetIndex.coerceIn(0, size - 1)
    if (target == fromIndex) return false
    val item = removeAt(fromIndex)
    add(target, item)
    return true
}
