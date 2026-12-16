package com.vestra.dressing.engine

import kotlin.math.abs
import kotlin.math.ln

/**
 * Exact 2D Thin-Plate Spline (TPS) interpolator with Tikhonov regularization.
 *
 * Maps normalized garment coordinates (u, v) in [0..1] to stage pixel coordinates (x, y)
 * by minimizing total bending energy across control point pairs:
 *   f(u, v) = a0 + a1*u + a2*v + sum_i w_i * U(||(u, v) - p_i||)
 * where U(r) = r^2 * ln(r^2 + EPS).
 */
class ThinPlateSpline2D private constructor(
    private val srcPts: List<Pair<Float, Float>>,
    private val weightsX: DoubleArray,
    private val weightsY: DoubleArray
) {
    fun evaluate(u: Float, v: Float): Pair<Float, Float> {
        val k = srcPts.size
        var x = weightsX[k] + weightsX[k + 1] * u + weightsX[k + 2] * v
        var y = weightsY[k] + weightsY[k + 1] * u + weightsY[k + 2] * v

        for (i in 0 until k) {
            val dx = (u - srcPts[i].first).toDouble()
            val dy = (v - srcPts[i].second).toDouble()
            val r2 = dx * dx + dy * dy
            if (r2 > 1e-10) {
                val kern = r2 * ln(r2 + 1e-10)
                x += weightsX[i] * kern
                y += weightsY[i] * kern
            }
        }
        return x.toFloat() to y.toFloat()
    }

    companion object {
        fun fit(
            correspondences: List<Pair<Pair<Float, Float>, Pair<Float, Float>>>,
            regularization: Double = 2e-3
        ): ThinPlateSpline2D? {
            if (correspondences.size < 3) return null
            val k = correspondences.size
            val dim = k + 3
            val mat = Array(dim) { DoubleArray(dim) }
            val rhsX = DoubleArray(dim)
            val rhsY = DoubleArray(dim)

            val src = correspondences.map { it.first }
            for (i in 0 until k) {
                val (ui, vi) = src[i]
                for (j in i until k) {
                    if (i == j) {
                        mat[i][j] = regularization
                    } else {
                        val dx = (ui - src[j].first).toDouble()
                        val dy = (vi - src[j].second).toDouble()
                        val r2 = dx * dx + dy * dy
                        val uVal = if (r2 > 1e-10) r2 * ln(r2 + 1e-10) else 0.0
                        mat[i][j] = uVal
                        mat[j][i] = uVal
                    }
                }
                mat[i][k] = 1.0
                mat[i][k + 1] = ui.toDouble()
                mat[i][k + 2] = vi.toDouble()

                mat[k][i] = 1.0
                mat[k + 1][i] = ui.toDouble()
                mat[k + 2][i] = vi.toDouble()

                rhsX[i] = correspondences[i].second.first.toDouble()
                rhsY[i] = correspondences[i].second.second.toDouble()
            }

            // Tiny diagonal stabilizer on affine block to guard degenerate/collinear inputs
            mat[k][k] = 1e-7
            mat[k + 1][k + 1] = 1e-7
            mat[k + 2][k + 2] = 1e-7

            val solX = solveLinearSystem(mat.map { it.copyOf() }.toTypedArray(), rhsX) ?: return null
            val solY = solveLinearSystem(mat, rhsY) ?: return null

            return ThinPlateSpline2D(src, solX, solY)
        }

        private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
            val n = b.size
            val rhs = b.copyOf()

            for (col in 0 until n) {
                var pivotRow = col
                var bestAbs = abs(a[col][col])
                for (row in (col + 1) until n) {
                    val v = abs(a[row][col])
                    if (v > bestAbs) {
                        bestAbs = v
                        pivotRow = row
                    }
                }
                if (bestAbs < 1e-12) return null

                if (pivotRow != col) {
                    val tmpRow = a[col]
                    a[col] = a[pivotRow]
                    a[pivotRow] = tmpRow
                    val tmpVal = rhs[col]
                    rhs[col] = rhs[pivotRow]
                    rhs[pivotRow] = tmpVal
                }

                val pivot = a[col][col]
                for (row in (col + 1) until n) {
                    val factor = a[row][col] / pivot
                    if (factor == 0.0) continue
                    for (c in col until n) {
                        a[row][c] -= factor * a[col][c]
                    }
                    rhs[row] -= factor * rhs[col]
                }
            }

            val sol = DoubleArray(n)
            for (row in (n - 1) downTo 0) {
                var sum = rhs[row]
                for (c in (row + 1) until n) {
                    sum -= a[row][c] * sol[c]
                }
                sol[row] = sum / a[row][row]
            }
            return sol
        }
    }
}
