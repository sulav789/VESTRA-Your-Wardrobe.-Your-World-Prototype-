package com.vestra.dressing.engine

import com.vestra.core.model.GarmentTransform

/**
 * Immutable snapshot stack for Undo / Redo across manual garment adjustments
 * (translation, scaling, rotation, z-order, tucking, and reset actions).
 */
class TransformHistory(
    private val maxDepth: Int = 40
) {
    private val undoStack = ArrayDeque<Map<String, GarmentTransform>>()
    private val redoStack = ArrayDeque<Map<String, GarmentTransform>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordBeforeChange(currentTransforms: Map<String, GarmentTransform>) {
        if (undoStack.lastOrNull() == currentTransforms) return
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(currentTransforms.toMap())
        redoStack.clear()
    }

    fun undo(currentTransforms: Map<String, GarmentTransform>): Map<String, GarmentTransform>? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(currentTransforms.toMap())
        return previous
    }

    fun redo(currentTransforms: Map<String, GarmentTransform>): Map<String, GarmentTransform>? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(currentTransforms.toMap())
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
