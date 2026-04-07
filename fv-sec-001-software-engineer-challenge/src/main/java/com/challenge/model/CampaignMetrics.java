package com.challenge.model;

/**
 * Holds aggregated metrics for a single advertising campaign.
 * <p>
 * This class accumulates raw counters (impressions, clicks, spend, conversions)
 * and computes derived metrics (CTR, CPA) on demand to avoid stale calculations.
 * </p>
 */
public class CampaignMetrics {

    private final String campaignId;
    private long totalImpressions;
    private long totalClicks;
    private double totalSpend;
    private long totalConversions;

    public CampaignMetrics(String campaignId) {
        this.campaignId = campaignId;
    }

    /**
     * Accumulates a single row's values into this campaign's running totals.
     *
     * @param impressions number of impressions from one CSV row
     * @param clicks      number of clicks from one CSV row
     * @param spend       advertising cost from one CSV row
     * @param conversions number of conversions from one CSV row
     */
    public void accumulate(long impressions, long clicks, double spend, long conversions) {
        this.totalImpressions += impressions;
        this.totalClicks += clicks;
        this.totalSpend += spend;
        this.totalConversions += conversions;
    }

    /**
     * Merges another CampaignMetrics instance into this one. Useful for parallel stream reduction.
     *
     * @param other the other metrics to accumulate into this one
     * @return this instance (for method chaining)
     */
    public CampaignMetrics merge(CampaignMetrics other) {
        this.totalImpressions += other.totalImpressions;
        this.totalClicks += other.totalClicks;
        this.totalSpend += other.totalSpend;
        this.totalConversions += other.totalConversions;
        return this;
    }


    /**
     * Click-Through Rate = total_clicks / total_impressions.
     *
     * @return CTR value, or 0.0 if there are no impressions
     */
    public double getCtr() {
        if (totalImpressions == 0) {
            return 0.0;
        }
        return (double) totalClicks / totalImpressions;
    }

    /**
     * Cost Per Acquisition = total_spend / total_conversions.
     *
     * @return CPA value, or {@code Double.NaN} if conversions are zero
     */
    public double getCpa() {
        if (totalConversions == 0) {
            return Double.NaN;
        }
        return totalSpend / totalConversions;
    }

    /**
     * Checks whether this campaign has at least one conversion,
     * meaning CPA is computable and meaningful.
     */
    public boolean hasConversions() {
        return totalConversions > 0;
    }

    public String getCampaignId() {
        return campaignId;
    }

    public long getTotalImpressions() {
        return totalImpressions;
    }

    public long getTotalClicks() {
        return totalClicks;
    }

    public double getTotalSpend() {
        return totalSpend;
    }

    public long getTotalConversions() {
        return totalConversions;
    }

    @Override
    public String toString() {
        return String.format("CampaignMetrics{id=%s, impressions=%d, clicks=%d, spend=%.2f, conversions=%d, CTR=%.6f, CPA=%s}",
                campaignId, totalImpressions, totalClicks, totalSpend, totalConversions,
                getCtr(), hasConversions() ? String.format("%.2f", getCpa()) : "N/A");
    }
}
