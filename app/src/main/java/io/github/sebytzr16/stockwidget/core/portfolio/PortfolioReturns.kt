package io.github.sebytzr16.stockwidget.core.portfolio

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln1p

enum class PortfolioReturnIssue { NOT_ENOUGH_HISTORY, MISSING_CASH_FLOWS, NO_RETURN, OUT_OF_RANGE, TOTAL_LOSS }

data class PortfolioPerformance(
    /** Returns as fractions, e.g. 0.05 for 5%. */
    val twr: BigDecimal? = null,
    val xirr: Double? = null,
    val twrIssue: PortfolioReturnIssue? = PortfolioReturnIssue.NOT_ENOUGH_HISTORY,
    val xirrIssue: PortfolioReturnIssue? = PortfolioReturnIssue.NOT_ENOUGH_HISTORY,
    val shortened: Boolean = false,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)

/**
 * A cash-flow-adjusted growth chain, indexed like the points it was built from. A day whose
 * value is unknown leaves a null entry, but compounding continues across the gap using the
 * last known close as the base.
 */
internal data class GrowthChain(
    val series: List<BigDecimal?>,
    val finalFactor: BigDecimal?,
    val invested: Boolean,
)

internal data class ReturnWindow(val first: Int, val last: Int, val interrupted: Boolean)

object PortfolioReturns {
    private val mc = MathContext.DECIMAL128
    private const val MAX_XIRR = 100.0 // 10,000% as a fraction
    private const val XIRR_TOLERANCE = 1e-13

    internal fun isValidXirr(rate: Double) = rate > -1.0 && rate <= MAX_XIRR

    internal fun returnWindow(points: List<PortfolioHistoryPoint>): ReturnWindow? {
        val last = points.indexOfLast { it.marketValue != null && it.contributions != null }
        if (last <= 0) return null
        val firstPriced = points.indexOfFirst { it.marketValue != null && it.contributions != null }
        // An unknown flow breaks the chain. The next complete valuation is a new baseline.
        val lastUnknownFlow = (last downTo (firstPriced + 1)).firstOrNull {
            points[it].netInvestmentCash == null || points[it].contributions == null
        } ?: firstPriced
        val first = (lastUnknownFlow until last).firstOrNull {
            points[it].marketValue != null && points[it].contributions != null
        } ?: last
        return ReturnWindow(first, last, interrupted = lastUnknownFlow > firstPriced)
    }

    fun calculate(points: List<PortfolioHistoryPoint>): PortfolioPerformance {
        val (first, last, interrupted) = returnWindow(points) ?: return PortfolioPerformance()
        if (first == last) {
            val issue = if (interrupted) PortfolioReturnIssue.MISSING_CASH_FLOWS
                else PortfolioReturnIssue.NOT_ENOUGH_HISTORY
            val dated = hasEnoughHistory(points.first().date, points[last].date)
            return PortfolioPerformance(
                twrIssue = issue,
                xirrIssue = if (dated) issue else PortfolioReturnIssue.NOT_ENOUGH_HISTORY,
            )
        }
        val window = points.subList(first, last + 1)
        if (window.any { (it.marketValue?.signum() ?: 0) < 0 }) return PortfolioPerformance()
        val chain = growthChain(window)
        val twr = chain.finalFactor?.takeIf { chain.invested }?.subtract(BigDecimal.ONE)
        val investorCash = investorFlows(window)
        val flows = netFlows(investorCash.orEmpty())
        // Netting drops a zero terminal balance. For a complete loss the last
        // valuation still dates the loss, even though it contributes no cash.
        val totalLoss = window.last().marketValue?.signum() == 0 &&
            flows.isNotEmpty() && flows.all { it.value.signum() < 0 }
        val enoughHistory = when {
            investorCash == null -> hasEnoughHistory(window.first().date, window.last().date)
            totalLoss -> hasEnoughHistory(flows.first().key, window.last().date)
            else -> hasEnoughHistory(flows)
        }
        var aboveLimit = false
        val xirr = solveXirr(flows) { aboveLimit = true }
        return PortfolioPerformance(
            twr = twr,
            xirr = xirr,
            twrIssue = when {
                twr != null -> null
                chain.invested -> PortfolioReturnIssue.NO_RETURN
                else -> PortfolioReturnIssue.NOT_ENOUGH_HISTORY
            },
            xirrIssue = when {
                xirr != null -> null
                !enoughHistory -> PortfolioReturnIssue.NOT_ENOUGH_HISTORY
                investorCash == null -> PortfolioReturnIssue.MISSING_CASH_FLOWS
                totalLoss -> PortfolioReturnIssue.TOTAL_LOSS
                aboveLimit -> PortfolioReturnIssue.OUT_OF_RANGE
                else -> PortfolioReturnIssue.NO_RETURN
            },
            shortened = first != 0 || last != points.lastIndex,
            from = window.first().date,
            to = window.last().date,
        )
    }

    @Suppress("ReturnCount")
    internal fun growthChain(points: List<PortfolioHistoryPoint>): GrowthChain {
        val series = ArrayList<BigDecimal?>(points.size)
        var compounded: BigDecimal? = BigDecimal.ONE
        var base: BigDecimal? = null
        var baseContributions: BigDecimal? = null
        var pendingCash: BigDecimal? = BigDecimal.ZERO
        var invested = false
        for (point in points) {
            val value = point.marketValue
            if (base == null) {
                if (value != null && point.contributions != null) {
                    base = value
                    baseContributions = point.contributions
                    pendingCash = BigDecimal.ZERO
                    series += compounded
                } else {
                    series += null
                }
                continue
            }
            val cash = point.netInvestmentCash
            if (value == null || point.contributions == null) {
                // Skip this day but carry its known cash into the next linked return.
                pendingCash = if (pendingCash == null || cash == null) null else pendingCash + cash
                series += null
                continue
            }
            val flow = point.contributions - baseContributions!!
            val segmentCash = if (pendingCash == null || cash == null) null else pendingCash + cash
            if (segmentCash == null) {
                compounded = null
            } else {
                val opening = base!!
                // With close-only valuations, treat net inflows as opening capital and
                // net outflows as closing cash for every linked interval.
                val denominator = opening + flow.max(BigDecimal.ZERO)
                val ending = value - flow.min(BigDecimal.ZERO) + segmentCash
                if (denominator.signum() > 0 && ending.signum() >= 0) {
                    invested = true
                    compounded = compounded?.multiply(ending.divide(denominator, mc), mc)
                } else if (denominator.signum() != 0 || ending.signum() != 0) {
                    compounded = null
                }
            }
            base = value
            baseContributions = point.contributions
            pendingCash = BigDecimal.ZERO
            series += compounded
        }
        return GrowthChain(series, compounded, invested)
    }

    /**
     * XIRR only needs the endpoint values and the investor flows, so a missing intermediate
     * price does not make it unavailable.
     */
    private fun investorFlows(points: List<PortfolioHistoryPoint>): List<Pair<LocalDate, BigDecimal>>? {
        val first = points.first().marketValue ?: return null
        val last = points.last().marketValue ?: return null
        var previousContributions = points.first().contributions ?: return null
        val flows = mutableListOf(points.first().date to first.negate())
        for (index in 1..points.lastIndex) {
            val point = points[index]
            val contributions = point.contributions ?: return null
            val investmentCash = point.netInvestmentCash ?: return null
            val flow = contributions - previousContributions
            val investorFlow = investmentCash - flow
            if (investorFlow.signum() != 0) flows += point.date to investorFlow
            previousContributions = contributions
        }
        flows += points.last().date to last
        return flows
    }

    /** Spreadsheet XIRR convention: investor-signed cash flows and actual days divided by 365. */
    fun xirr(cashFlows: List<Pair<LocalDate, BigDecimal>>): Double? = solveXirr(netFlows(cashFlows))

    private fun netFlows(cashFlows: List<Pair<LocalDate, BigDecimal>>): List<Map.Entry<LocalDate, BigDecimal>> {
        val net = sortedMapOf<LocalDate, BigDecimal>()
        for ((date, cash) in cashFlows) net[date] = (net[date] ?: BigDecimal.ZERO) + cash
        return net.entries.filter { it.value.signum() != 0 }
    }

    // A long chart window can have only a few days of actual investment.
    private fun hasEnoughHistory(flows: List<Map.Entry<LocalDate, BigDecimal>>) =
        flows.isNotEmpty() && hasEnoughHistory(flows.first().key, flows.last().key)

    private fun hasEnoughHistory(start: LocalDate, end: LocalDate) = end.toEpochDay() - start.toEpochDay() >= 30

    private fun solveXirr(
        flows: List<Map.Entry<LocalDate, BigDecimal>>,
        onAboveLimit: () -> Unit = {},
    ): Double? {
        if (!hasEnoughHistory(flows)) return null
        if (flows.none { it.value.signum() < 0 } || flows.none { it.value.signum() > 0 }) return null
        val scale = flows.maxOf { it.value.abs() }
        val firstDay = flows.first().key.toEpochDay()
        val years = flows.map { (it.key.toEpochDay() - firstDay) / 365.0 }
        val amounts = flows.map { it.value.divide(scale, mc).toDouble() }
        if (amounts.any { it == 0.0 }) return null

        // Solve in log(1 + rate). Shift the exponent when the rate is negative to keep
        // every discount weight finite, and measure the residual relative to cash at that rate.
        fun discounted(logRate: Double): Pair<Double, Double> {
            val origin = if (logRate < 0.0) years.last() else 0.0
            var sum = 0.0
            var correction = 0.0
            var magnitude = 0.0
            var slope = 0.0
            for (i in amounts.indices) {
                val value = amounts[i] * exp((origin - years[i]) * logRate)
                val corrected = value - correction
                val next = sum + corrected
                correction = (next - sum) - corrected
                sum = next
                magnitude += abs(value)
                slope += (origin - years[i]) * value
            }
            return sum / magnitude to slope / magnitude
        }

        fun residual(logRate: Double) = discounted(logRate).first
        val minLog = ln1p(Math.nextUp(-1.0))
        val maxLog = ln1p(MAX_XIRR)
        fun rate(logRate: Double): Double? =
            if (logRate == maxLog) MAX_XIRR else expm1(logRate).takeIf(::isValidXirr)

        val guess = ln1p(0.10)
        // Search outward from the spreadsheet guess for a sign change within the allowed rates.
        val initial = residual(guess)
        if (abs(initial) <= XIRR_TOLERANCE) return rate(guess)
        var left = guess
        var right = guess
        var leftValue = initial
        var rightValue = initial
        var step = 0.125
        while (left > minLog || right < maxLog) {
            val nextLeft = (left - step).coerceAtLeast(minLog)
            val nextRight = (right + step).coerceAtMost(maxLog)
            val nextLeftValue = residual(nextLeft)
            val nextRightValue = residual(nextRight)
            if (abs(nextLeftValue) <= XIRR_TOLERANCE) return rate(nextLeft)
            if (abs(nextRightValue) <= XIRR_TOLERANCE) return rate(nextRight)
            val bracket = when {
                nextLeftValue * leftValue <= 0.0 -> nextLeft to left
                nextRightValue * rightValue <= 0.0 -> right to nextRight
                else -> null
            }
            if (bracket != null) {
                var (low, high) = bracket
                val lowSign = residual(low) < 0.0
                var estimate = (low + high) / 2
                repeat(100) {
                    val (value, slope) = discounted(estimate)
                    if (!value.isFinite()) return null
                    if (abs(value) <= XIRR_TOLERANCE) return rate(estimate)
                    if ((value < 0.0) == lowSign) low = estimate else high = estimate
                    val next = estimate - value / slope
                    estimate = if (next > low && next < high) next else (low + high) / 2
                }
                return null
            }
            left = nextLeft
            right = nextRight
            leftValue = nextLeftValue
            rightValue = nextRightValue
            step = (step * 1.5).coerceAtMost(4.0)
        }
        // At infinite positive rates only the first flow remains. Opposite signs
        // guarantee a root beyond the cap, unlike a generic failure to converge.
        if ((rightValue < 0.0) != (amounts.first() < 0.0)) onAboveLimit()
        return null
    }
}
