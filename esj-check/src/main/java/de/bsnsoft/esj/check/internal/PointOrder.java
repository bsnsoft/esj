package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.check.AnswerPoint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The order of the points of an answer: money first.
 *
 * <p>Where an answer has more than five points, a person reads the first three. So the
 * points stand in this order, and within one group in the order they were found:
 *
 * <ol>
 *   <li>another account on the pages, or an account that is missing there or in the data;</li>
 *   <li>amounts: totals, line amounts, prices, decimals;</li>
 *   <li>a PDF with active content, which is to be cleared before the file is opened;</li>
 *   <li>tax: the VAT breakdown, rates, categories, VAT numbers;</li>
 *   <li>mandatory data: a missing field, a missing party, date or number;</li>
 *   <li>the rest: the file, the profile, the signature, the container.</li>
 * </ol>
 *
 * <p>A point is placed by its rule where it has one, and a value missing on the pages by the
 * business term it is, so that it stands beside the rule about the same value.
 */
public final class PointOrder {

    /** More points than this, and a person reads only the first {@link #READ}. */
    public static final int MANY = 5;

    /** How many points a person reads of many. */
    public static final int READ = 3;

    private static final int ACCOUNT = 0;
    private static final int AMOUNT = 1;
    private static final int TAX = 2;
    private static final int MANDATORY = 3;
    private static final int REST = 4;

    /** The finding of a PDF that carries scripts or actions. */
    static final String ACTIVE_CONTENT = "PDF-ACTIVE-CONTENT";

    /** The rules about the account a transfer is paid to. */
    private static final Set<String> ACCOUNT_RULES = Set.of("BR-50", "BR-61");

    /** The rules about amounts, apart from the decimal rules. */
    private static final Set<String> AMOUNT_RULES = Set.of("BR-12", "BR-13", "BR-14",
            "BR-15", "BR-24", "BR-26", "BR-27", "BR-28", "BR-31", "BR-36", "BR-41", "BR-43",
            "BR-CO-10", "BR-CO-11", "BR-CO-12", "BR-CO-13", "BR-CO-15", "BR-CO-16");

    /** The rules about tax that carry no category in their identifier. */
    private static final Set<String> TAX_RULES = Set.of("BR-45", "BR-46", "BR-47", "BR-48",
            "BR-CO-03", "BR-CO-04", "BR-CO-09", "BR-CO-14", "BR-CO-17", "BR-CO-18");

    /** The rules of one VAT category, such as {@code BR-S-08} or {@code BR-AE-10}. */
    private static final Pattern CATEGORY_RULE =
            Pattern.compile("BR-(S|Z|E|AE|K|G|O|IG|IP|L|M|B)-[0-9]+");

    /** The rules of the core model that ask for a value, such as {@code BR-06}. */
    private static final Pattern NUMBERED_RULE = Pattern.compile("BR-[0-9]+");

    /** The terms of an account. */
    private static final Set<String> ACCOUNT_TERMS = Set.of("BT-84", "BT-85", "BT-86");

    /** The terms of an amount. */
    private static final Set<String> AMOUNT_TERMS = Set.of("BT-92", "BT-99", "BT-106",
            "BT-107", "BT-108", "BT-109", "BT-112", "BT-113", "BT-114", "BT-115", "BT-131",
            "BT-136", "BT-141", "BT-146", "BT-148");

    /** The terms of tax. */
    private static final Set<String> TAX_TERMS = Set.of("BT-31", "BT-48", "BT-63", "BT-110",
            "BT-111", "BT-116", "BT-117", "BT-118", "BT-119", "BT-120", "BT-121", "BT-151",
            "BT-152");

    private PointOrder() {
    }

    /**
     * Sorts points money first, keeping the order of points of one group.
     *
     * @param points the points
     * @return the points in order
     */
    public static List<AnswerPoint> sort(List<AnswerPoint> points) {
        List<AnswerPoint> sorted = new ArrayList<>(points);
        sorted.sort(Comparator.comparingInt(PointOrder::key));
        return sorted;
    }

    /**
     * The place of a point in the order: twice its group, and a PDF with active content
     * right behind the amounts, before tax.
     */
    private static int key(AnswerPoint point) {
        if (point.topic() == AnswerPoint.Topic.CONTAINER
                && point.rule().filter(ACTIVE_CONTENT::equals).isPresent()) {
            return 2 * AMOUNT + 1;
        }
        return 2 * rank(point);
    }

    /**
     * Returns the group of a point: 0 for the account, 1 for amounts, 2 for tax, 3 for
     * mandatory data, 4 for the rest.
     *
     * @param point the point
     * @return the group
     */
    public static int rank(AnswerPoint point) {
        switch (point.topic()) {
            case PAGE_ACCOUNT:
                return ACCOUNT;
            case PAGE_VALUE:
                return byTerms(point.paths(), MANDATORY);
            case RULE:
            case PROFILE_RULE:
                return point.rule().map(PointOrder::byRule).orElse(REST);
            default:
                return REST;
        }
    }

    private static int byRule(String rule) {
        if (ACCOUNT_RULES.contains(rule)) {
            return ACCOUNT;
        }
        if (AMOUNT_RULES.contains(rule) || rule.startsWith("BR-DEC-")) {
            return AMOUNT;
        }
        if (TAX_RULES.contains(rule) || CATEGORY_RULE.matcher(rule).matches()) {
            return TAX;
        }
        if (NUMBERED_RULE.matcher(rule).matches() || rule.startsWith("BR-CO-")
                || rule.startsWith("ESJ-L3-MISSING-")) {
            return MANDATORY;
        }
        return REST;
    }

    /** The group of the terms a point is about, or the one given where they name none. */
    private static int byTerms(List<String> paths, int otherwise) {
        int best = otherwise;
        for (String path : paths) {
            String term = path.substring(path.lastIndexOf('/') + 1);
            if (ACCOUNT_TERMS.contains(term)) {
                best = Math.min(best, ACCOUNT);
            } else if (AMOUNT_TERMS.contains(term)) {
                best = Math.min(best, AMOUNT);
            } else if (TAX_TERMS.contains(term)) {
                best = Math.min(best, TAX);
            }
        }
        return best;
    }
}
