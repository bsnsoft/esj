package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.PageSize;
import de.bsnsoft.esj.render.RenderLanguage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The letter layout: the invoice as the letter a business sends, on a {@link Sheet}.
 *
 * <p>It puts a value where the reader of a letter looks for it, and writes a code by its
 * name: the recipient goes into the address field of a window envelope, the facts a reader
 * looks for first — number, dates, references — stand in the reference line under it, the
 * lines are a table, the totals are a narrow block on the right, the payment details follow
 * with the code of a credit transfer beside them ({@link EpcQrCode}), and the sender's own
 * business details stand in the foot of the first page, in the band the page reserves for
 * them before it is filled. The names come out of {@link DisplayNames}; the code itself is
 * written behind its name only where {@link LetterOptions#codes()} asks for it.
 *
 * <p>The type of the document gives the letter its title, with the invoices it refers to
 * under it, and a credit note is called one where an invoice word would say the opposite —
 * its number, its date, the amount it closes with ({@link #CREDIT_NOTES}). A letter whose
 * reader is not the party that pays — a credit note, a self-billed invoice
 * ({@link #SELF_BILLED}) — carries no payment code. Nothing else of the letter depends on
 * the type.
 *
 * <p>What the letter has no place of its own for is either on the closed list of
 * {@link Omission} or it is printed: under the heading <i>Further details</i>, with its
 * label and its semantic path, exactly as in the generic layout. Values on the list are left
 * out and reported ({@link #notPrinted()}); where {@link LetterOptions#furtherDetails()} asks
 * for everything, they and every code the page wrote by name stand under that heading too.
 *
 * <p>Nothing is derived: no carried-forward sum, no computed gross figure, no sentence of its
 * own about the invoice. What is done to a value is formatting — the number picture and the
 * date picture of the language, an account identifier that is an IBAN written in groups of
 * four, the two dates of a period written as one field, and the category of a VAT breakdown
 * written as one sentence with its reason.
 *
 * <h2>The geometry</h2>
 *
 * <p>The address field, the information block beside it and the fold and punch marks sit at
 * the distances DIN 5008 gives for a business letter, which are the distances a window
 * envelope and a two-hole punch are built to. On US Letter the same distances from the top
 * left corner are used, because the envelope is what they are for and not the paper.
 *
 * <p>The address field is the one block those distances own. Everything else the letter
 * writes — the reference line, the title, the notes, the tables, the totals, the payment
 * block, the closing section and the foot — stands between the left and the right margin,
 * so that a template whose letterhead prints a decorated edge keeps the text clear of it by
 * saying so in {@code margins}. The address field cannot: the hole of a window envelope is
 * where it is.
 */
final class LetterLayout extends InvoiceLayout {

    /** The type size of the title of the letter. */
    private static final float TITLE_SIZE = 14f;

    /** The type size of the recipient in the address field. */
    private static final float RECIPIENT_SIZE = 10f;

    /** The type size of the sender line above the recipient. */
    private static final float SENDER_SIZE = 6.4f;

    /** The type size of a value of the information block and of the reference line. */
    private static final float INFO_SIZE = 8f;

    /** The type size of a label over a value of the reference line. */
    private static final float REFERENCE_LABEL_SIZE = 6.4f;

    /** The air between two columns of the reference line. */
    private static final float REFERENCE_GAP = 10f;

    /**
     * The narrowest column the reference line is set in.
     *
     * <p>It decides how many columns a paper gets: as many as fit, and no more than
     * {@link #REFERENCE_MAX_COLUMNS}. The text width of A4 and of US Letter in this layout
     * is the same 180 mm, which gives five; a template that keeps its text clear of a
     * decorated edge gets three or four out of what is left.
     */
    private static final float REFERENCE_MIN_COLUMN = 95f;

    /** The most columns the reference line is set in, however wide the paper is. */
    private static final int REFERENCE_MAX_COLUMNS = 5;

    /**
     * The narrowest column of a reference line that takes one column more than its paper
     * gives it, so that its last field does not stand in a row of its own. A date, a number
     * of an order and a VAT identifier fit.
     */
    private static final float REFERENCE_TIGHT_COLUMN = 75f;

    /** The air under one row of the reference line. */
    private static final float REFERENCE_ROW_GAP = 5f;

    /** The air over the rule that closes the reference line, and under it. */
    private static final float REFERENCE_RULE_GAP = 4f;

    /** The air under one paragraph of a list at the end of the letter. */
    private static final float LIST_GAP = 2f;

    /** The air under a paragraph between the title and the table of lines. */
    private static final float PARAGRAPH_GAP = 4f;

    /** The type size of a note above the table of lines. */
    private static final float NOTE_SIZE = 8.6f;

    /**
     * The type size of a line of the letter foot.
     *
     * <p>Not the size of a remark. What stands there is the seller's address, its contact
     * and its registers, and those are read off a page, off a scan and by somebody whose
     * eyes are not what they were.
     */
    private static final float FOOT_SIZE = 7.5f;

    /** The type size of a remark: the subject of a note, a row under a row of the totals. */
    private static final float SMALL_SIZE = 6.8f;

    /** The air over the rule of the letter foot, which the text of the page stops at. */
    private static final float FOOT_AIR = 6f;

    /** The type size of a row of the totals. */
    private static final float TOTAL_SIZE = 8.8f;

    /** The type size of the amount due, which is the figure the letter is about. */
    private static final float DUE_SIZE = 10.4f;

    /** How far the text of the letter stands from the left edge of the paper. */
    static final float LEFT = 20f * Sheet.MM;

    /** How far from the left edge the text of the letter ends. */
    static final float RIGHT_EDGE = 200f * Sheet.MM;

    /** How wide the address field is. */
    private static final float WINDOW_WIDTH = 85f * Sheet.MM;

    /** How tall it is. */
    private static final float WINDOW_HEIGHT = 45f * Sheet.MM;

    /** How much of its top the sender line takes. */
    private static final float SENDER_BAND = 5f * Sheet.MM;

    /** The most lines of the sender line that stand in that band, clear of the recipient. */
    private static final int SENDER_LINES = 2;

    /** How far from the left edge the information block begins. */
    private static final float INFO_LEFT = 125f * Sheet.MM;

    /** How far below the top edge it begins. */
    private static final float INFO_TOP = 45f * Sheet.MM;

    /** The narrowest the information block is allowed to become between the margins. */
    private static final float INFO_MIN_WIDTH = 100f;

    /** The air between the printed head of a letterhead and the block under it. */
    private static final float INFO_HEAD_GAP = 8f;

    /** The white the letter keeps below its text, which the page footer sits in. */
    static final float BOTTOM = 25f * Sheet.MM;

    /**
     * The white a page after the first keeps above everything it carries.
     *
     * <p>The compact head stands under it and the text of the page under the head
     * ({@link Sheet#headOnFollowingPages(float)}), so a template that states a top margin
     * for its following sheet keeps both of them off what that sheet prints. Twenty
     * millimetres is what a business letter gives a following page; the head, its rule
     * and the air under the rule take nine more, and the text begins under them.
     */
    static final float FOLLOWING_TOP = 20f * Sheet.MM;

    /** The air between the head of the letter and the text under it. */
    static final float BODY_GAP = 8f * Sheet.MM;

    /** How wide the block of totals is. */
    private static final float TOTALS_WIDTH = 85f * Sheet.MM;

    /** The air under one row of the totals. */
    private static final float ROW_GAP = 1.4f;

    /** The air between two columns of the letter foot. */
    private static final float FOOT_GAP = 14f;

    /** The air between the rule of the letter foot and the columns under it. */
    private static final float FOOT_BAND_GAP = 5f;

    /** The letters and digits an account identifier is grouped in where it is an IBAN. */
    private static final int IBAN_GROUP = 4;

    /**
     * How wide the payment code is, quiet zone included.
     *
     * <p>Thirty millimetres is the size a code of this kind is printed at on paper a
     * person holds: a telephone reads it from a hand's distance, and a symbol of the
     * version the guideline bounds it at still has modules of half a millimetre.
     */
    private static final float CODE_SIDE = 30f * Sheet.MM;

    /** The air between the payment block and the code standing to the right of it. */
    private static final float CODE_GAP = 10f;

    /** The air between the code and the word under it. */
    private static final float CODE_CAPTION_GAP = 3f;

    /** The qualifier a code list puts behind a name to tell it from another one. */
    private static final Pattern BRACKETED =
            Pattern.compile("\\s*[\\[(][^\\])]*[\\])]\\s*$");

    /**
     * The document types of UNTDID 1001 whose name is a credit note.
     *
     * <p>A credit note is the seller owing the buyer, and the letter says so in the three
     * places where a word of an invoice would say the opposite: the number and the date in
     * the reference line are those of a credit note, the figure the totals close with is
     * the amount credited, and no payment code asks the reader to pay
     * ({@link #readerPays()}). Everything else of the letter reads the same, and the title
     * names the type as it does for every type. The set is the codes the table of names of
     * this module calls a credit note, and a test holds the two together.
     */
    static final Set<String> CREDIT_NOTES = Set.of("81", "83", "261", "262", "296", "308",
            "381", "396", "420", "502", "503", "532");

    /**
     * The document types of UNTDID 1001 that are self-billed and not a credit note.
     *
     * <p>The buyer issues a self-billed invoice on the seller's behalf and sends it to the
     * seller, so the one who reads it is the party the payment goes to, and a payment code
     * under it would ask them to pay into their own account ({@link #readerPays()}). In
     * every other respect it is the letter of an invoice: its number is an invoice number
     * and its totals close with the amount due. The set is the codes the table of names of
     * this module calls self-billed, less the two credit notes among them, and a test holds
     * the two together.
     */
    static final Set<String> SELF_BILLED = Set.of("389", "471", "473", "500", "501", "527");

    /** White space of any kind and length between two words. */
    private static final Pattern WHITE_SPACE = Pattern.compile("[\\s\\p{Z}]+");

    /** The full stop a sentence ends with. */
    private static final Pattern FULL_STOP = Pattern.compile("\\.[\\s\\p{Z}]*$");

    /** The terms of a period: its first day, and the last day that belongs to it. */
    private static final Map<String, String> PERIODS =
            Map.of("BT-73", "BT-74", "BT-134", "BT-135");

    /** The quantity a unit belongs to, which decides between the names of one and of more. */
    private static final Map<String, String> QUANTITIES =
            Map.of("BT-130", "BT-129", "BT-150", "BT-149");

    /**
     * The most preceding invoices the line under the title names. A document that refers
     * to more is a statement a line does not hold, and they stand as a paragraph under it.
     */
    private static final int MOST_PRECEDING = 3;

    private final LetterOptions letter;

    /** The codes a name was written for, each once, by list and then by code. */
    private final Map<String, Field> codes = new TreeMap<>();

    /** The codes of {@link #codes} whose name stands on a page, by the same keys. */
    private final Set<String> named = new HashSet<>();

    /** The values the letter leaves out and a caller is told about, in canonical order. */
    private final List<NotPrinted> notPrinted = new ArrayList<>();

    /**
     * The values among {@link #notPrinted} a block left out while it drew the rest of its
     * group. They count as placed from then on, so that nothing under the block picks them up.
     */
    private final Set<SemanticPath> withheld = new HashSet<>();

    /** The values among {@link #withheld} a displayed figure stands in the place of. */
    private final Set<SemanticPath> replaced = new HashSet<>();

    /** The lines of the recipient the address field had no room for. */
    private final List<String> unaddressed = new ArrayList<>();

    /**
     * What stands behind the payment block under the heading of the seller, one list per
     * paragraph: the columns of the foot where the foot does not carry them, or the name and
     * the address where the letterhead prints the rest.
     */
    private List<List<String>> behindThePayment = List.of();

    /** Whether the line over the address field shows the sender, and shows it whole. */
    private boolean senderLineWhole;

    /** Whether the VAT accounting currency was written with the VAT total stated in it. */
    private boolean accountingCurrencyShown;

    /** The title of the letter, which is also the head of every page after the first. */
    private String title = "";

    /** The title as page one writes it, which is the same but for a code behind a name. */
    private String titleShown = "";

    /**
     * Prepares the letter layout of a document.
     *
     * @param document the document
     * @param registry the registry the types and the English labels come from
     * @param language the language of the rendering
     * @param sheet    the sheet to draw on
     * @param template the branded template, or {@code null} for a letter on plain paper
     * @param letter   what the sender decided about the letter itself
     * @param mark     the mark of a hybrid invoice, or {@code null} for none
     */
    LetterLayout(SemanticDocument document, Registry registry, RenderLanguage language,
                 Sheet sheet, Template template, LetterOptions letter, TitleMark mark) {
        super(letter.codes() ? Aside.foreign(document) : document, registry, language, sheet,
                template, mark);
        this.letter = letter;
        if (letter.codes() && sheet != null) {
            sheet.fonts().withAsides();
        }
    }

    /**
     * Returns the margins of the first page of a letter: the text begins under the address
     * field and the information block beside it.
     *
     * @param letter what the sender decided about the letter
     * @param size   the paper
     * @return the margins
     */
    static Margins marginsFirst(LetterOptions letter, PageSize size) {
        float top = letter.window() == LetterOptions.Window.NONE
                ? INFO_TOP
                : letter.window().topInMillimetres() * Sheet.MM + WINDOW_HEIGHT + BODY_GAP;
        return new Margins(LEFT, rightMargin(size), top, BOTTOM);
    }

    /**
     * Returns the margins of every page after the first, whose top holds the compact head.
     *
     * @param size the paper
     * @return the margins
     */
    static Margins marginsFollowing(PageSize size) {
        return new Margins(LEFT, rightMargin(size), FOLLOWING_TOP, BOTTOM);
    }

    /**
     * Returns the white right of the text, so that the text and the information block end
     * at the same place whatever the paper is.
     */
    private static float rightMargin(PageSize size) {
        return Math.max(size.width() - RIGHT_EDGE, 10f);
    }

    /** Whether the sum of the invoice lines was written as the closing row of the table. */
    private boolean sumOnTheTable;

    /** Draws the whole letter and writes its heads and footers. */
    @Override
    void draw() {
        reserve();
        // Every page after the first is opened under the compact head, so the room for it
        // is kept before one is opened. A letter whose document states neither a type nor
        // a number has no head to write and keeps nothing. Under the rule of the head the
        // page keeps the air page one keeps under the rule of its title before the first
        // section — the rule's own height, then a section's gap — so whatever opens a page
        // after the first stands where the first section of the letter stands under its
        // title.
        if (!documentTitle().isEmpty()) {
            sheet.headOnFollowingPages(SECTION_GAP);
        }
        // The head data is taken before anything is drawn, because the foot of the first
        // page prints what is left of the seller and two of these fields — the VAT
        // identifier and the tax number — belong beside the address rather than under the
        // letter. Where they stand on the page is decided further down.
        List<Field> reference = referenceFields();
        float lowest = head(reference);
        // The foot of the first page is furniture and is drawn before the letter is
        // written: the page it stands on has to know how much of itself it has for text.
        footOfTheFirstPage();
        settle(lowest);
        if (letter.window() == LetterOptions.Window.NONE) {
            flowRecipient();
        }
        referenceLine(reference);
        title();
        opening();
        lines();
        documentAllowancesAndCharges("BG-20", Word.ALLOWANCES);
        documentAllowancesAndCharges("BG-21", Word.CHARGES);
        totals();
        taxRepresentative();
        payment();
        sellerDetails();
        attachments();
        furtherDetails();
        sheet.finish(identity(), Word.PAGE_OF.in(language), title);
    }

    @Override
    List<NotPrinted> notPrinted() {
        return List.copyOf(notPrinted);
    }

    /**
     * Collects everything the letter shows without drawing it, in the order {@link #draw()}
     * collects it, so that a value goes to the same block in both. The recipient is taken
     * whole, because there is no envelope to fit; the seller's details are the columns of
     * the foot, because there is no foot to run out of room in; and no payment code is
     * collected, because a text has none.
     *
     * @return the letter, as data
     */
    Model model() {
        reserve();
        List<Field> reference = referenceFields();
        List<String> recipient = recipient(Float.MAX_VALUE, Float.MAX_VALUE);
        List<List<String>> seller = foot();
        String preceding = titleLines();
        List<Field> facts = new ArrayList<>(reference);
        precedingList().ifPresent(facts::add);
        List<Note> notes = noteList();
        deliveryAddress().ifPresent(facts::add);
        LineTable lines = lineTable();
        AdjustmentTable allowances = adjustmentTable("BG-20");
        AdjustmentTable charges = adjustmentTable("BG-21");
        List<Row> totals = totalRows(List.of());
        List<String> vat = vatSentences();
        Optional<Field> representative = representative();
        List<List<Field>> payment = paymentParts();
        List<String> attachments = attachmentList();
        leaveOut();
        List<Field> rest = disambiguate(remainingFields());
        return new Model(seller, List.copyOf(recipient), title, preceding, List.copyOf(facts),
                notes, lines, allowances, charges, totals, vat, representative.orElse(null),
                payment, attachments, codeRows(), rest, notPrinted());
    }

    // ---------------------------------------------------------------- what a layout decides

    @Override
    float itemColumnWeight() {
        return 4.2f;
    }

    @Override
    float lineColumnWeight() {
        return 0.8f;
    }

    @Override
    boolean ruleUnderEveryLine() {
        return true;
    }

    /**
     * Hangs the sum of the invoice lines on the table of them: the figure in the column
     * the net amount of every line stands in, under the rule that closes the table.
     *
     * <p>BT-106 is the one total that is a statement about the table above it rather than
     * about the invoice, and a reader checks it by running down that column. Standing at
     * the head of the block of totals it was a figure in a different column, in a
     * different width, a section away from the figures it is the sum of. It is written
     * here and therefore not written there; a document that states it without stating a
     * single line keeps it in the block, since there is no table for it to close.
     *
     * @param netAmount the column the net amount of a line stands in
     * @return the row that closes the table, or {@code null} where the document states
     *         no sum of its lines
     */
    @Override
    Table.Closing closingRow(int netAmount) {
        for (SemanticPath totals : instances(SemanticPath.root(), "BG-22")) {
            SemanticPath path = path(totals, "BT-106");
            String value = read(path);
            if (value.isEmpty()) {
                continue;
            }
            place(path, value);
            sumOnTheTable = true;
            // The header of the column names the currency, so the figure does not.
            return new Table.Closing(label(path), value, netAmount);
        }
        return null;
    }

    /**
     * Returns a percentage as the document wrote it — {@code 19 %}, {@code 7 %},
     * {@code 10,7 %} — and every other value the way the generic layout writes it.
     *
     * <p>A rate on a letter is read as a word and not as a figure in a column of money:
     * two decimal places behind every rate are two digits that say nothing, and a reader
     * who has to tell 19 from 19.5 is told by the digits the document states. Nothing is
     * rounded and no digit of the value is lost — only the trailing zeros of the fraction,
     * which the figure does not carry. It holds for every percentage of the letter: the
     * rate of a line, the rate of a VAT category, and the percentage of an allowance or a
     * charge.
     */
    @Override
    String formatted(SemanticType type, String content) {
        return Formats.asWritten(type, content, language);
    }

    /** Returns a text with the code in parentheses behind it, where the letter shows codes. */
    @Override
    String codeBehind(String text, String termId, String code) {
        return letter.codes() && nameOf(termId, code).isPresent()
                ? text + " " + Aside.of("(" + code + ")") : text;
    }

    /** Returns a cell with the code on a line under it, where the letter shows codes. */
    @Override
    String codeUnder(String cell, String termId, String code) {
        return letter.codes() && nameOf(termId, code).isPresent()
                ? cell + "\n" + Aside.of(code) : cell;
    }

    /**
     * Leaves out the code of a text the page writes ({@link Omission#TECHNICAL}): the reader
     * has the sender's own words. A letter that shows codes writes it behind them, and one of
     * everything under its own label. So does every letter with a code whose text is missing.
     */
    @Override
    String inWords(String text, SemanticPath code) {
        String stated = read(code);
        if (text.isBlank() || stated.isEmpty()) {
            return text;
        }
        if (letter.codes()) {
            place(code, stated);
            return text + " " + Aside.of("(" + stated + ")");
        }
        if (!letter.furtherDetails()) {
            withhold(code);
        }
        return text;
    }

    /**
     * Returns the name of a code, and remembers that the page wrote it. A code no table of
     * names knows is written as the code it is.
     */
    @Override
    String codeName(String termId, String code) {
        Optional<String> name = nameOf(termId, code);
        name.ifPresent(written -> remember(termId, code, written));
        return name.orElse(code);
    }

    /**
     * Returns the name a table of this repository gives a code, without remembering it.
     *
     * <p>A name is remembered where it is written, and a page writes a name only where it
     * has room for it: the country of a recipient the address field could not hold whole is
     * still written, under the title, and is remembered either way.
     *
     * @param termId the identifier of the term the code belongs to
     * @param code   the code, as the document spells it
     * @return the name, or empty where no table of this repository names it
     */
    private Optional<String> nameOf(String termId, String code) {
        if (code.isEmpty()) {
            return Optional.empty();
        }
        return DisplayNames.CodeList.of(codeList(termId))
                .flatMap(list -> DisplayNames.of(list, code, language));
    }

    /** Remembers a code the page wrote the name of, under the list it belongs to. */
    private void remember(String termId, String code, String name) {
        DisplayNames.CodeList.of(codeList(termId))
                .ifPresent(list -> record(list, code, name));
    }

    /**
     * Returns the name of a unit beside a quantity: the name of more than one where the
     * quantity is not exactly one, and the name the page writes rather than the name the
     * code list carries.
     */
    @Override
    String unitShown(SemanticPath prefix, String term, String quantity) {
        String code = cell(prefix, term);
        Optional<DisplayNames.CodeList> list = DisplayNames.CodeList.of(codeList(term));
        if (code.isEmpty() || list.isEmpty()) {
            return code;
        }
        boolean several = !quantity.isEmpty() && !isOne(quantity);
        Optional<String> name = several
                ? DisplayNames.ofSeveral(list.get(), code, language)
                : DisplayNames.of(list.get(), code, language);
        if (name.isEmpty()) {
            return code;
        }
        // What is listed is the name of one, which is the name the code list carries: the
        // line under the closing heading is the fact behind the word on the page.
        DisplayNames.of(list.get(), code, language)
                .ifPresent(written -> record(list.get(), code, written));
        return onPage(name.get());
    }

    /**
     * Returns the name of a unit as a quantity is written with it.
     *
     * <p>A code list tells two units apart that a page does not have to: it calls MIN
     * <i>minute [unit of time]</i> because it also carries a minute of arc, and TNE
     * <i>tonne (metric ton)</i> because a ton is not one everywhere. Beside a figure that
     * reads <i>30</i>, the bracket is not a disambiguation but noise. A letter that lists
     * its codes carries the name of the list there word for word.
     *
     * @param name the name the table carries
     * @return the name a quantity is written with
     */
    static String onPage(String name) {
        return BRACKETED.matcher(name).replaceFirst("");
    }

    /**
     * Returns what hangs under a row of the table of lines: one line per allowance, per
     * charge and per attribute of the item, and then whatever else the line carries.
     *
     * <p>A line-level allowance is five business terms, and five label-and-value lines per
     * allowance under a row are the data sheet this layout exists to replace: a row of
     * seven allowances closed a page by itself. On one line the five read as the one thing
     * they are — what was taken off, what of, and why — and nothing is combined into a
     * figure or into a sentence: every value stands beside the word for it, and a value the
     * layout has no word for stands there too, under the label the model gives it.
     */
    @Override
    List<String> lineDetails(SemanticPath line) {
        List<String> details = new ArrayList<>();
        for (SemanticPath attribute : instances(child(line, "BG-31"), "BG-32")) {
            details.add(attribute(attribute));
        }
        if (!letter.furtherDetails()) {
            priceOfOne(line);
        }
        // The period of a line and the quantity its unit price is a price for are two
        // terms each that say one thing; they read as one line for the same reason an
        // allowance does.
        for (String group : new String[] {"BG-26", "BG-29"}) {
            List<String> written = detailsOf(collect(child(line, group)));
            if (!written.isEmpty()) {
                details.add(String.join(" · ", written));
            }
        }
        for (SemanticPath allowance : instances(line, "BG-27")) {
            details.add(adjustment(allowance, Word.LINE_ALLOWANCE, "BT-136", "BT-137",
                    "BT-138", "BT-139", "BT-140"));
        }
        for (SemanticPath charge : instances(line, "BG-28")) {
            details.add(adjustment(charge, Word.LINE_CHARGE, "BT-141", "BT-142", "BT-143",
                    "BT-144", "BT-145"));
        }
        details.addAll(detailsOf(collect(line)));
        return details;
    }

    /**
     * Leaves out the net unit price a displayed figure took the column of, with the quantity
     * it is a price for ({@link Omission#REPLACED}). A letter asked for further details hangs
     * both under the row, where {@link #lineDetails(SemanticPath)} finds them.
     */
    @Override
    void unitPriceReplaced(SemanticPath line) {
        if (letter.furtherDetails()) {
            return;
        }
        for (String term : new String[] {"BT-146", "BT-149", "BT-150"}) {
            SemanticPath path = path(line, "BG-29", term);
            withhold(path);
            replaced.add(path);
        }
    }

    /**
     * Leaves out a price base quantity of one in the unit the line is invoiced in
     * ({@link Omission#REPEATED}): a unit price without a quantity is the price of one, so
     * the line the two would hang under the row says what the column above it says.
     */
    private void priceOfOne(SemanticPath line) {
        SemanticPath price = child(line, "BG-29");
        SemanticPath quantity = path(price, "BT-149");
        SemanticPath unit = path(price, "BT-150");
        String stated = content(quantity);
        String code = content(unit);
        if (content(path(price, "BT-146")).isEmpty() || placed.contains(quantity)
                || !(stated.isEmpty() || isOne(stated))
                || !(code.isEmpty() || code.equals(content(path(line, "BT-130"))))) {
            return;
        }
        place(quantity, stated);
        place(unit, code);
    }

    /**
     * Returns a collected value as the generic layout has it, with two exceptions. A code is
     * written by its name, as the letter writes it everywhere: the country an item comes from,
     * and the unit and the VAT category of a sub line of the XRechnung extension. And the two
     * dates of a period are one field: <i>Leistungszeitraum: 05.01.2026 – 07.01.2026</i>. It is
     * how the period of a line, and of a sub line, hangs under its row.
     */
    @Override
    Field collected(SemanticPath prefix, SemanticPath path, SemanticValue value) {
        String term = path.term();
        boolean begins = PERIODS.containsKey(term);
        if (!begins && !PERIODS.containsValue(term)) {
            return byName(prefix, path).orElseGet(() -> super.collected(prefix, path, value));
        }
        String from = "";
        String until = "";
        if (begins) {
            from = withComponents(path, value);
            SemanticPath end = child(path.prefix(path.segments().size() - 1),
                    PERIODS.get(term));
            if (!placed.contains(end)) {
                until = read(end);
                place(end, until);
            }
        } else {
            // The first day stands before the last one in the canonical order, so a last
            // day met here is one whose period states no first day.
            until = withComponents(path, value);
        }
        return new Field(term,
                groupQualifier(prefix, path) + Word.SERVICE_PERIOD.in(language),
                period(from, until), false);
    }

    /**
     * Returns a collected code by the name a table of this repository gives it, under the word
     * that goes with a name — the register calls some of these terms a code — or empty for a
     * value that is no such code.
     */
    private Optional<Field> byName(SemanticPath prefix, SemanticPath path) {
        String term = path.term();
        String code = content(path);
        Optional<DisplayNames.CodeList> list = DisplayNames.CodeList.of(codeList(term));
        if (list.isEmpty() || nameOf(term, code).isEmpty()) {
            return Optional.empty();
        }
        SemanticPath group = path.prefix(path.segments().size() - 1);
        String quantity = QUANTITIES.get(term);
        String name = list.get() == DisplayNames.CodeList.UNIT
                ? unitShown(group, term,
                        quantity == null ? "" : content(child(group, quantity)))
                : codeName(term, code);
        Word word = "BT-159".equals(term) ? Word.COUNTRY_OF_ORIGIN : list.get().word();
        return Optional.of(new Field(term, groupQualifier(prefix, path) + word.in(language),
                codeBehind(name, term, code), false));
    }

    /**
     * Returns a period as one text: both days, the one day where they are the same, and
     * <i>ab</i> or <i>bis</i> before the one that is stated alone.
     *
     * @param from  the first day as the page writes it, or the empty string
     * @param until the last day, or the empty string
     * @return the text, empty where neither is stated
     */
    private String period(String from, String until) {
        if (from.isEmpty()) {
            return until.isEmpty() ? "" : Word.PERIOD_UNTIL.in(language) + " " + until;
        }
        if (until.isEmpty()) {
            return Word.PERIOD_FROM.in(language) + " " + from;
        }
        return from.equals(until) ? from : from + " – " + until;
    }

    /** Returns the one line an item attribute takes: what it is called and what it says. */
    private String attribute(SemanticPath attribute) {
        String named = join(Word.ITEM_ATTRIBUTE.in(language), cell(attribute, "BT-160"));
        String value = cell(attribute, "BT-161");
        return rest(value.isEmpty() ? named : named + ": " + value, attribute);
    }

    /**
     * Returns the one line an allowance or a charge on an invoice line takes.
     *
     * @param group      the group instance
     * @param word       what the line calls it
     * @param amountTerm the term of the amount
     * @param baseTerm   the term of the amount it was worked out on
     * @param rateTerm   the term of the percentage
     * @param reasonTerm the term of the reason in words
     * @param codeTerm   the term of the code of the reason
     * @return the line
     */
    private String adjustment(SemanticPath group, Word word, String amountTerm,
                              String baseTerm, String rateTerm, String reasonTerm,
                              String codeTerm) {
        List<String> parts = new ArrayList<>();
        parts.add(join(word.in(language), amount(cell(group, amountTerm))));
        String percentage = cell(group, rateTerm);
        if (!percentage.isEmpty()) {
            parts.add(join(Word.COLUMN_PERCENTAGE.in(language), percentage));
        }
        String base = cell(group, baseTerm);
        if (!base.isEmpty()) {
            parts.add(join(Word.COLUMN_BASE.in(language), amount(base)));
        }
        String reason = inWords(cell(group, reasonTerm), path(group, codeTerm));
        if (!reason.isEmpty()) {
            parts.add(reason);
        }
        return rest(String.join(" · ", parts), group);
    }

    /** Appends whatever a group carries beyond the terms the line already named. */
    private String rest(String line, SemanticPath group) {
        StringBuilder text = new StringBuilder(line);
        for (Field field : collect(group)) {
            text.append(" · ").append(field.label()).append(' ').append(field.value());
        }
        return text.toString();
    }

    /**
     * Returns the VAT of a row of a table: the rate the document states.
     *
     * <p>A column of a line is narrow and a category of the standard has a long name —
     * <i>Steuerschuldnerschaft des Leistungsempfängers</i> is one — so the name goes where
     * there is room for it and where a reader looks for it anyway: into the sentence under
     * the block of totals ({@link #vatSentences()}), which names the category of every
     * breakdown. A category no breakdown names is listed under the closing heading, so a rate
     * of zero can always be traced back to the category it belongs to. Where the document
     * states no rate at all, the cell carries the name rather than nothing.
     */
    @Override
    String vatShown(SemanticPath prefix, String categoryTerm, String rateTerm) {
        String category = cell(prefix, categoryTerm);
        String rate = cell(prefix, rateTerm);
        Optional<String> name = nameOf(categoryTerm, category);
        // A category no table of this repository names is written as the code it is, beside
        // the rate: the closing heading carries no line for it, so the cell is the only
        // place a reader would meet it.
        if (name.isEmpty()) {
            return join(rate, category);
        }
        if (rate.isEmpty() || standardRate(category, prefix, rateTerm)) {
            remember(categoryTerm, category, name.get());
        } else {
            list(categoryTerm, category, name.get());
        }
        return codeUnder(rate.isEmpty() ? name.get() : rate, categoryTerm, category);
    }

    /**
     * Tells whether a rate says the category it stands for: a rate above zero beside the word
     * VAT is the standard rate, and naming that would only be the page saying the same thing
     * twice. Every other category is told by its name.
     */
    private boolean standardRate(String category, SemanticPath prefix, String rateTerm) {
        if (!"S".equals(category)) {
            return false;
        }
        try {
            return new BigDecimal(content(path(prefix, rateTerm))).signum() > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Remembers a code whose name the page writes, under the list it belongs to. */
    private void record(DisplayNames.CodeList list, String code, String name) {
        codes.putIfAbsent(key(list, code),
                new Field(code, list.word().in(language), code + " = " + name, false));
        named.add(key(list, code));
    }

    /** Lists a code that stands for a value of the page without its name standing there. */
    private void list(String termId, String code, String name) {
        DisplayNames.CodeList.of(codeList(termId)).ifPresent(list -> codes.putIfAbsent(
                key(list, code),
                new Field(code, list.word().in(language), code + " = " + name, false)));
    }

    /** Returns the key a code is listed under: by list, and then by code. */
    private static String key(DisplayNames.CodeList list, String code) {
        return list.ordinal() + "|" + code;
    }

    // ---------------------------------------------------------------- the head of the letter

    /**
     * Draws the address field, and the information block beside it where the template
     * asked for the block rather than for the reference line, on the first page.
     *
     * @param reference the head data, for the block
     * @return the lower edge of the address field or the y the block ends at, whichever is
     *         lower, so that the text can begin under it
     */
    private float head(List<Field> reference) {
        float lowest = sheet.pageHeight();
        if (letter.window() != LetterOptions.Window.NONE) {
            lowest -= letter.window().topInMillimetres() * Sheet.MM;
            window(lowest);
            lowest -= WINDOW_HEIGHT;
        }
        return letter.information() == LetterOptions.Information.BLOCK
                ? Math.min(lowest, information(reference)) : lowest;
    }

    /**
     * Draws the sender line and the recipient into the address field.
     *
     * @param top the upper edge of the field
     */
    private void window(float top) {
        Fonts.Face face = sheet.fonts().regular();
        String sender = senderLine();
        List<String> wrapped =
                Sheet.wrap(face.showable(sender), face, SENDER_SIZE, WINDOW_WIDTH);
        senderLineWhole = wrapped.size() <= SENDER_LINES;
        if (!senderLineWhole) {
            // The band over the recipient is as tall as it is. What does not fit gives way in
            // the middle, so that the town at the end stays.
            sender = wrapped.get(0) + "\n" + Sheet.shortened(
                    String.join(" ", wrapped.subList(1, wrapped.size())), WINDOW_WIDTH, face,
                    SENDER_SIZE);
        }
        if (!sender.isEmpty()) {
            sheet.blockAt(sender, LEFT, top, WINDOW_WIDTH, face, SENDER_SIZE, palette.muted());
        }
        float y = top - SENDER_BAND;
        for (String line : recipient(WINDOW_WIDTH, WINDOW_HEIGHT - SENDER_BAND)) {
            y -= sheet.blockAt(line, LEFT, y, WINDOW_WIDTH, face, RECIPIENT_SIZE,
                    palette.text());
        }
    }

    /**
     * Writes the recipient at the head of the letter in the ordinary flow, which is what a
     * letter with no address field carries instead of one — a letter that is not posted,
     * or one whose letterhead prints an address field of its own.
     */
    private void flowRecipient() {
        Fonts.Face face = sheet.fonts().regular();
        List<String> written = recipient(sheet.width(), Float.MAX_VALUE);
        if (written.isEmpty()) {
            return;
        }
        for (String line : written) {
            sheet.block(line, sheet.left(), sheet.width(), face, RECIPIENT_SIZE,
                    palette.text());
        }
        sheet.down(BODY_GAP);
    }

    /**
     * Returns the one line above the address field: the sender, as an envelope shows it.
     *
     * <p>Nothing here is marked placed. The line repeats what the letter says elsewhere, in
     * its foot or behind the payment block, and a repetition that claimed a value would take
     * it away from the place it belongs. The one letter it is not a repetition in is the one
     * whose letterhead prints the details, and that one claims them ({@link #nameAndAddress()}).
     */
    private String senderLine() {
        SemanticPath seller = SemanticPath.group("/BG-4");
        SemanticPath address = child(seller, "BG-5");
        List<String> parts = new ArrayList<>();
        for (SemanticPath path : List.of(path(seller, "BT-27"), path(address, "BT-35"))) {
            String value = read(path);
            if (!value.isEmpty()) {
                parts.add(value);
            }
        }
        String town = join(read(path(address, "BT-38")), read(path(address, "BT-37")));
        if (!town.isEmpty()) {
            parts.add(town);
        }
        if (abroad()) {
            String code = read(path(address, "BT-40"));
            parts.add(codeBehind(nameOf("BT-40", code).orElse(code), "BT-40", code));
        }
        return String.join(" · ", parts);
    }

    /**
     * Tells whether the seller states a country that is not the buyer's. One both share goes
     * without saying on a letter, which is how an address is written.
     */
    private boolean abroad() {
        String seller = content(SemanticPath.of("/BG-4/BG-5/BT-40"));
        return !seller.isEmpty()
                && !seller.equals(content(SemanticPath.of("/BG-7/BG-8/BT-55")));
    }

    /**
     * Returns the lines of the recipient that the room they have holds, keeps the ones it
     * does not hold for {@link #opening()}, and marks the values of both placed.
     *
     * @param width  how wide a line may be
     * @param budget how tall the whole block may be
     * @return the lines
     */
    private List<String> recipient(float width, float budget) {
        SemanticPath buyer = SemanticPath.group("/BG-7");
        SemanticPath address = child(buyer, "BG-8");
        Bounded block = new Bounded(width, budget);
        for (SemanticPath path : List.of(path(buyer, "BT-44"), path(buyer, "BT-45"),
                path(address, "BT-50"), path(address, "BT-51"), path(address, "BT-163"))) {
            block.add(read(path), path);
        }
        SemanticPath post = path(address, "BT-53");
        SemanticPath city = path(address, "BT-52");
        block.add(join(read(post), read(city)), post, city);
        SemanticPath subdivision = path(address, "BT-54");
        block.add(read(subdivision), subdivision);
        SemanticPath country = path(address, "BT-55");
        String code = read(country);
        block.add(codeBehind(codeName("BT-55", code), "BT-55", code), country);
        unaddressed.addAll(block.left());
        return block.lines();
    }

    /**
     * The lines of a block and the room they have.
     *
     * <p>The address field of a window envelope is a hole of a stated size, so what
     * decides whether a line belongs in it is how tall the line turns out and not how many
     * lines came before: a recipient of five values whose name wraps over three lines is
     * taller than one of seven that do not. A line the block has no room for is kept, and
     * the letter writes it under its title, with the words that say what it continues.
     *
     * <p>The block closes at the first line it cannot hold, and the shorter lines behind
     * that one are not slipped in above it. An address is read from the top down: what a
     * full field has to lose is its tail, never the name of the addressee with the street
     * and the town left standing under the gap.
     */
    private final class Bounded {

        private final List<String> written = new ArrayList<>();
        private final List<String> left = new ArrayList<>();
        private final float width;
        private final float budget;
        private float used;
        private boolean full;

        Bounded(float width, float budget) {
            this.width = width;
            this.budget = budget;
        }

        /**
         * Adds a line where the block still has the height for it, and keeps it where the
         * block has not.
         *
         * @param line  the line, empty for a value the document does not carry
         * @param shown the paths the line writes, marked placed
         */
        void add(String line, SemanticPath... shown) {
            if (line.isEmpty()) {
                return;
            }
            for (SemanticPath path : shown) {
                place(path, read(path));
            }
            if (full || !holds(line)) {
                full = true;
                left.add(line);
                return;
            }
            written.add(line);
        }

        /** Tells whether the block has the height for a line, and takes it if it has. */
        private boolean holds(String line) {
            // A block without a bound holds every line, and is what the text rendering
            // asks for: it has no sheet to measure on and no envelope to fit.
            if (budget == Float.MAX_VALUE) {
                return true;
            }
            float height = Sheet.measure(line, sheet.fonts().regular(), RECIPIENT_SIZE, width);
            if (used + height > budget) {
                return false;
            }
            used += height;
            return true;
        }

        /** Returns the lines the block holds. */
        List<String> lines() {
            return written;
        }

        /** Returns the lines it has no room for. */
        List<String> left() {
            return left;
        }
    }

    /**
     * Returns the number, the dates and the references a reader looks for before reading
     * anything else, in the order a business letter names them, and marks them placed.
     *
     * <p>The seller's VAT identifier and its tax registration identifier close the list
     * where the document states them. They are what a recipient checks a business invoice
     * by, and the foot of a letter stands on its last page: the two belong on the page a
     * reader has in front of them. The buyer's VAT identifier stands before them, under a
     * label that says whose it is: an intra-community supply and a reverse charge are
     * invoices the buyer's identifier belongs on. A value taken here is placed, so nothing
     * else of the letter prints it a second time.
     *
     * <p>The same list stands in the reference line and in the information block. Which of
     * the two the letter draws is a decision about the paper and not about the invoice.
     *
     * @return the fields, with every label that two of them share made unambiguous
     */
    private List<Field> referenceFields() {
        SemanticPath buyer = SemanticPath.group("/BG-7");
        SemanticPath seller = SemanticPath.group("/BG-4");
        SemanticPath delivery = SemanticPath.group("/BG-13");
        List<Field> fields = new ArrayList<>();
        // The number and the date of a credit note are called what they are. The due date
        // keeps its name: it is the date the document states, whoever owes whom.
        if (creditNote()) {
            reference(fields, SemanticPath.of("/BT-1"), Word.CREDIT_NOTE_NUMBER);
            reference(fields, SemanticPath.of("/BT-2"), Word.CREDIT_NOTE_DATE);
        } else {
            reference(fields, SemanticPath.of("/BT-1"));
            reference(fields, SemanticPath.of("/BT-2"));
        }
        reference(fields, SemanticPath.of("/BT-166"));
        reference(fields, path(delivery, "BT-72"));
        fields.addAll(collect(child(delivery, "BG-14")));
        reference(fields, SemanticPath.of("/BT-7"));
        vatPoint(fields, SemanticPath.of("/BT-8"));
        for (String term : new String[] {"/BT-9", "/BT-10", "/BT-13", "/BT-14", "/BT-12",
                                         "/BT-11", "/BT-15", "/BT-16", "/BT-197", "/BT-17",
                                         "/BT-18", "/BT-19", "/BT-167"}) {
            reference(fields, SemanticPath.of(term));
        }
        reference(fields, path(buyer, "BT-46"), Word.CUSTOMER_NUMBER);
        reference(fields, path(buyer, "BT-48"), Word.CUSTOMER_VAT_IDENTIFIER);
        reference(fields, path(seller, "BT-31"),
                content(path(buyer, "BT-48")).isEmpty() ? Word.VAT_IDENTIFIER
                        : Word.SELLER_VAT_IDENTIFIER);
        reference(fields, path(seller, "BT-32"), Word.TAX_NUMBER);
        return disambiguate(fields);
    }

    /**
     * Draws the information block beside the address field, for paper whose top right is
     * free.
     *
     * <p>It begins at the place DIN 5008 gives it, or under the printed head the template
     * declares, whichever is lower, and it ends at the right margin rather than at a fixed
     * width — a template that keeps its text clear of a decorated edge keeps this block
     * clear of it too. Where the margins leave it less than {@link #INFO_MIN_WIDTH}, it
     * starts further left instead of becoming a column of broken words.
     *
     * @param fields the head data
     * @return the y the block ended at
     */
    private float information(List<Field> fields) {
        float right = sheet.right();
        float x = Math.max(sheet.left(), Math.min(INFO_LEFT, right - INFO_MIN_WIDTH));
        float top = sheet.pageHeight()
                - Math.max(INFO_TOP, letter.printedHead() + INFO_HEAD_GAP);
        return top - fieldsAt(fields, x, top, Math.max(right - x, INFO_MIN_WIDTH),
                0.5f, INFO_SIZE);
    }

    /**
     * Draws the reference line: the number, the dates and the references across the text
     * width, under the address zone and over the title, closed by a fine rule.
     *
     * <p>It is the default, and it is the one form of the head data that asks nothing of
     * the paper. A letterhead prints its own contact block at the top right, or a
     * decorated edge, or both; the block of DIN 5008 sits in that corner and a template
     * has to measure its way around it. The reference line stands in the flow between the
     * margins, so it is clear of whatever the letterhead prints as soon as the margins are.
     *
     * <p>Small labels stand over their values in equal columns, as many as the text width
     * holds, and the fields run on into further rows. A value too wide for one column takes
     * two, and one too wide for two wraps inside its cell: a value never reaches into the
     * column beside it, because the cell beside it is a different fact. Where the last field
     * would be alone in its row, the line is set in one column more, if that saves the row:
     * a row for one field costs the page as much as a row for five.
     *
     * @param fields the head data
     */
    private void referenceLine(List<Field> fields) {
        if (letter.information() != LetterOptions.Information.LINE || fields.isEmpty()) {
            return;
        }
        int columns = Math.max(1, Math.min(REFERENCE_MAX_COLUMNS,
                (int) Math.floor(sheet.width() / REFERENCE_MIN_COLUMN)));
        float column = referenceColumn(columns);
        List<List<Cell>> rows = rows(fields, columns, column);
        float tight = referenceColumn(columns + 1);
        if (rows.size() > 1 && rows.get(rows.size() - 1).size() == 1
                && tight >= REFERENCE_TIGHT_COLUMN) {
            List<List<Cell>> fewer = rows(fields, columns + 1, tight);
            if (fewer.size() < rows.size()) {
                rows = fewer;
                column = tight;
            }
        }
        for (List<Cell> row : rows) {
            drawReferenceRow(row, column);
        }
        sheet.down(REFERENCE_RULE_GAP);
        sheet.rule();
        sheet.down(REFERENCE_RULE_GAP);
    }

    /** Returns how wide a column of the reference line is where a row has so many of them. */
    private float referenceColumn(int columns) {
        return (sheet.width() - (columns - 1) * REFERENCE_GAP) / columns;
    }

    /**
     * Cuts the fields of the reference line into rows of a number of columns.
     *
     * @param fields  the fields
     * @param columns how many columns a row has
     * @param column  how wide one of them is
     * @return the rows
     */
    private List<List<Cell>> rows(List<Field> fields, int columns, float column) {
        List<List<Cell>> rows = new ArrayList<>();
        List<Cell> row = new ArrayList<>();
        int used = 0;
        for (Field field : fields) {
            int span = Math.min(columns, span(field, column));
            if (used + span > columns) {
                rows.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            row.add(new Cell(field, span));
            used += span;
        }
        if (!row.isEmpty()) {
            rows.add(row);
        }
        return rows;
    }

    /** Returns how many columns a field takes: two where one is too narrow for its value. */
    private int span(Field field, float column) {
        Fonts.Face face = sheet.fonts().regular();
        return Sheet.widestLine(face.showable(field.value()), face, INFO_SIZE) > column ? 2 : 1;
    }

    /** Returns how wide a cell of a span is, the columns it joins and the air between them. */
    private static float widthOf(int span, float column) {
        return span * column + (span - 1) * REFERENCE_GAP;
    }

    /** Draws one row of the reference line and moves the cursor under it. */
    private void drawReferenceRow(List<Cell> row, float column) {
        float height = 0;
        for (Cell cell : row) {
            height = Math.max(height, height(cell, column));
        }
        sheet.require(height + REFERENCE_ROW_GAP);
        float top = sheet.y();
        float x = sheet.left();
        Fonts.Face face = sheet.fonts().regular();
        for (Cell cell : row) {
            float width = widthOf(cell.span(), column);
            float y = top;
            for (String line : lines(cell.field().label(), REFERENCE_LABEL_SIZE, width)) {
                sheet.show(line, x, y - REFERENCE_LABEL_SIZE, face, REFERENCE_LABEL_SIZE,
                        palette.muted());
                y -= Sheet.lineHeight(REFERENCE_LABEL_SIZE);
            }
            for (String line : lines(cell.field().value(), INFO_SIZE, width)) {
                sheet.show(line, x, y - INFO_SIZE, face, INFO_SIZE, palette.text());
                y -= Sheet.lineHeight(INFO_SIZE);
            }
            x += width + REFERENCE_GAP;
        }
        sheet.down(height + REFERENCE_ROW_GAP);
    }

    /** Returns how tall a cell of the reference line turns out at a column width. */
    private float height(Cell cell, float column) {
        float width = widthOf(cell.span(), column);
        return lines(cell.field().label(), REFERENCE_LABEL_SIZE, width).size()
                        * Sheet.lineHeight(REFERENCE_LABEL_SIZE)
                + lines(cell.field().value(), INFO_SIZE, width).size()
                        * Sheet.lineHeight(INFO_SIZE);
    }

    /** Returns the lines a text takes in a cell of the reference line. */
    private List<String> lines(String text, float size, float width) {
        Fonts.Face face = sheet.fonts().regular();
        return Sheet.wrap(face.showable(text), face, size, width);
    }

    /**
     * Adds the value at a path to a block under a word of this layout rather than under
     * the label of the register, and marks it placed.
     *
     * @param fields the block
     * @param path   the path of the value
     * @param word   what this layout calls it
     */
    private void add(List<Field> fields, SemanticPath path, Word word) {
        document.value(path).ifPresent(value -> {
            if (placed.add(path)) {
                fields.add(new Field(path.term(), word.in(language),
                        withComponents(path, value), false));
            }
        });
    }

    /** Adds a term to the head data under the label of the model, and marks it placed. */
    private void reference(List<Field> fields, SemanticPath path) {
        reference(fields, path, label(path));
    }

    /**
     * Adds a term to the head data under a word of this layout, and marks it placed: BT-46 is
     * the buyer identifier of the standard, and at the head of a letter it is the customer
     * number, which is what a reader looks for there.
     */
    private void reference(List<Field> fields, SemanticPath path, Word word) {
        reference(fields, path, word.in(language));
    }

    /**
     * Adds a term to the head data as one field. An edition may let the document state a
     * reference more than once, and then the values stand beside one another in it.
     */
    private void reference(List<Field> fields, SemanticPath path, String name) {
        List<String> written = new ArrayList<>();
        for (SemanticPath one : occurrences(path)) {
            if (placed.add(one)) {
                written.add(compact(one));
            }
        }
        if (!written.isEmpty()) {
            fields.add(new Field(path.term(), name, String.join(", ", written), false));
        }
    }

    /** Returns the paths a term stands at: the path itself, or that path under every index. */
    private List<SemanticPath> occurrences(SemanticPath path) {
        if (document.value(path).isPresent()) {
            return List.of(path);
        }
        List<SemanticPath> found = new ArrayList<>();
        int depth = path.segments().size() + 1;
        for (SemanticPath candidate : under(document, path)) {
            if (candidate.segments().size() == depth) {
                found.add(candidate);
            }
        }
        return found;
    }

    /**
     * Returns a value with the identification scheme behind it as the code it is:
     * {@code 4399901000018 (0088)}. A value with any other component is written with the
     * names of its components.
     */
    private String compact(SemanticPath path) {
        SemanticValue value = document.value(path).orElseThrow();
        if (value.scheme() == null || value.schemeVersion() != null
                || value.mimeCode() != null || value.filename() != null) {
            return withComponents(path, value);
        }
        return shown(path, value) + " (" + value.scheme() + ")";
    }

    /**
     * Adds the code that says which event the VAT falls due with, by the name of the event
     * and under a label that goes with a name, <i>VAT point: delivery date</i>. A code this
     * layout has no name for keeps the label of the register.
     */
    private void vatPoint(List<Field> fields, SemanticPath path) {
        String code = read(path);
        if (code.isEmpty()) {
            return;
        }
        place(path, code);
        String name = codeName("BT-8", code);
        fields.add(new Field("BT-8",
                name.equals(code) ? label(path) : Word.CODE_VAT_POINT.in(language),
                codeBehind(name, "BT-8", code), false));
    }

    /**
     * Moves the cursor under the head of the letter. The margin of the page is there already
     * where nothing but the address field stands over the text; what moves the cursor is an
     * information block that reaches lower, or a template whose margin is less than that.
     */
    private void settle(float lowest) {
        float target = lowest - BODY_GAP;
        if (sheet.y() > target) {
            sheet.down(sheet.y() - target);
        }
    }

    /**
     * Returns what the title of the letter will say, without writing anything down and
     * without marking a value placed: the name of the document type and the number of the
     * document, which is also what the compact head of a following page carries.
     *
     * @return the title, empty where the document states neither
     */
    private String documentTitle() {
        SemanticPath type = SemanticPath.of("/BT-3");
        String code = read(type);
        return join(nameOf("BT-3", code).orElse(code), read(SemanticPath.of("/BT-1")));
    }

    /**
     * Writes the title of the letter: what kind of document this is, by name, and the
     * number it carries — and under it, where the document refers to earlier invoices,
     * which ones.
     */
    private void title() {
        String preceding = titleLines();
        if (title.isEmpty()) {
            return;
        }
        sheet.down(2f);
        titleRow(titleShown, TITLE_SIZE);
        if (!preceding.isEmpty()) {
            sheet.down(1f);
            sheet.block(preceding, sheet.left(), sheet.width(), sheet.fonts().regular(),
                    NOTE_SIZE, palette.text());
        }
        sheet.down(3f);
        sheet.rule();
    }

    /**
     * Sets the title of the letter and returns the line under it, marking what both show
     * placed: the type by name and the number, and where the title is not empty the
     * invoices the document refers to.
     *
     * @return the line under the title, or the empty string where there is none
     */
    private String titleLines() {
        SemanticPath type = SemanticPath.of("/BT-3");
        String code = read(type);
        String number = read(SemanticPath.of("/BT-1"));
        String kind = codeName("BT-3", code);
        place(type, code);
        title = join(kind, number);
        titleShown = join(codeBehind(kind, "BT-3", code), number);
        return title.isEmpty() ? "" : precedingInvoices();
    }

    /**
     * Returns the line under the title that names the invoices this document refers to
     * (BG-3), and marks their numbers and dates placed: <i>zur Rechnung RE-2026-0042 vom
     * 03.02.2026</i>, <i>to invoices A of …, B of …</i>.
     *
     * <p>A credit note, a corrected invoice or a final invoice is read against the invoice
     * it refers to, and a reader looks for that one under the title that says what the
     * letter is, not among the terms at its end. The line joins values with words and
     * computes nothing: the number and the date are the document's, written as the letter
     * writes a date, and a reference without a date is the number alone.
     *
     * <p>More than {@link #MOST_PRECEDING} of them, or one without its number, is not a
     * line under a title, and they stand as a paragraph of their own under it
     * ({@link #precedingList()}).
     *
     * @return the line, or the empty string where the title names none
     */
    private String precedingInvoices() {
        List<SemanticPath> preceding = instances(SemanticPath.root(), "BG-3");
        if (preceding.isEmpty() || preceding.size() > MOST_PRECEDING) {
            return "";
        }
        List<String> named = new ArrayList<>(preceding.size());
        for (SemanticPath invoice : preceding) {
            if (read(path(invoice, "BT-25")).isEmpty()) {
                return "";
            }
        }
        for (SemanticPath invoice : preceding) {
            named.add(preceding(invoice));
        }
        Word words = preceding.size() == 1 ? Word.PRECEDING_INVOICE : Word.PRECEDING_INVOICES;
        return words.in(language) + " " + String.join(", ", named);
    }

    /**
     * Returns a preceding invoice as its number, its date and, where the edition has a place
     * for it, its type by name, and marks them placed.
     */
    private String preceding(SemanticPath invoice) {
        String number = cell(invoice, "BT-25");
        String date = cell(invoice, "BT-26");
        String type = codeName("BT-202", cell(invoice, "BT-202"));
        return join(date.isEmpty() ? number
                        : join(number, Word.PRECEDING_OF.in(language) + " " + date),
                type.isEmpty() ? "" : "(" + type + ")");
    }

    /**
     * Returns the preceding invoices the line under the title did not name, as one paragraph,
     * and marks them placed.
     *
     * @return the paragraph, empty where there is none
     */
    private Optional<Field> precedingList() {
        List<String> named = new ArrayList<>();
        for (SemanticPath invoice : instances(SemanticPath.root(), "BG-3")) {
            if (!placed.contains(path(invoice, "BT-25"))
                    && !placed.contains(path(invoice, "BT-26"))) {
                String one = preceding(invoice);
                if (!one.isEmpty()) {
                    named.add(one);
                }
            }
        }
        return paragraph(Word.PRECEDING_LIST, "BG-3", named, ", ");
    }

    /**
     * Returns where the goods were delivered to, on one line as the sender line has an
     * address, and marks it placed: the name and the location identifier of the place, and
     * its address (BG-13 and BG-15).
     *
     * @return the paragraph, empty where the document states none of it
     */
    private Optional<Field> deliveryAddress() {
        SemanticPath delivery = SemanticPath.group("/BG-13");
        List<String> parts = new ArrayList<>();
        plain(parts, path(delivery, "BT-70"));
        address(parts, child(delivery, "BG-15"), "BT-75", "BT-76", "BT-165", "BT-78", "BT-77",
                "BT-79", "BT-80");
        identifier(parts, path(delivery, "BT-71"), Word.FOOT_IDENTIFIER);
        return paragraph(Word.DELIVERY_ADDRESS, "BG-15", parts, " · ");
    }

    /**
     * Returns the seller's tax representative on one line, with the VAT identifier the VAT of
     * this invoice is declared under, and marks it placed (BG-11 and BG-12).
     *
     * @return the paragraph, empty where the document names none
     */
    private Optional<Field> representative() {
        SemanticPath party = SemanticPath.group("/BG-11");
        List<String> parts = new ArrayList<>();
        plain(parts, path(party, "BT-62"));
        address(parts, child(party, "BG-12"), "BT-64", "BT-65", "BT-164", "BT-67", "BT-66",
                "BT-68", "BT-69");
        footLine(parts, path(party, "BT-63"), Word.VAT_IDENTIFIER.in(language) + " ");
        return paragraph(Word.TAX_REPRESENTATIVE, "BG-11", parts, " · ");
    }

    /**
     * Adds a postal address to the parts of a line, as the address field orders it: the three
     * address lines, the post code with the town, the subdivision and the country by name.
     */
    private void address(List<String> parts, SemanticPath address, String first, String second,
                         String third, String postCode, String town, String subdivision,
                         String country) {
        for (String term : new String[] {first, second, third}) {
            plain(parts, path(address, term));
        }
        String place = join(cell(address, postCode), cell(address, town));
        if (!place.isEmpty()) {
            parts.add(place);
        }
        plain(parts, path(address, subdivision));
        String code = cell(address, country);
        if (!code.isEmpty()) {
            parts.add(codeBehind(codeName(country, code), country, code));
        }
    }

    /** Returns a captioned paragraph of parts joined into one text, or nothing without one. */
    private Optional<Field> paragraph(Word caption, String group, List<String> parts,
                                      String between) {
        return parts.isEmpty() ? Optional.empty() : Optional.of(new Field(group,
                caption.in(language), String.join(between, parts), false));
    }

    /**
     * Writes what stands between the title and the table as paragraphs: the preceding
     * invoices the title has no line for, what the address field could not hold of the
     * recipient, the notes of the invoice, and where the goods went.
     */
    private void opening() {
        List<Field> before = new ArrayList<>();
        precedingList().ifPresent(before::add);
        paragraph(Word.BUYER_CONTINUED, "BG-8", unaddressed, " · ").ifPresent(before::add);
        List<Note> notes = noteList();
        Optional<Field> delivery = deliveryAddress();
        if (before.isEmpty() && notes.isEmpty() && delivery.isEmpty()) {
            return;
        }
        sheet.down(SECTION_GAP);
        before.forEach(this::captioned);
        Fonts.Face face = sheet.fonts().regular();
        for (Note note : notes) {
            if (!note.subject().isEmpty()) {
                sheet.block(note.subject(), sheet.left(), sheet.width(), face,
                        SMALL_SIZE, palette.muted());
            }
            if (!note.text().isEmpty()) {
                sheet.block(note.text(), sheet.left(), sheet.width(), face, NOTE_SIZE,
                        palette.text());
            }
            for (Field field : note.rest()) {
                sheet.block(field.label() + ": " + field.value(), sheet.left(), sheet.width(),
                        face, SMALL_SIZE, palette.muted());
            }
            sheet.down(PARAGRAPH_GAP);
        }
        delivery.ifPresent(this::captioned);
    }

    /** Writes a paragraph under a small caption, whole on one page where a page could hold it. */
    private void captioned(Field field) {
        Fonts.Face face = sheet.fonts().regular();
        float height = Sheet.measure(field.label(), face, SMALL_SIZE, sheet.width())
                + Sheet.measure(field.value(), face, NOTE_SIZE, sheet.width());
        sheet.require(height <= sheet.nextPageHeight() ? height
                : Sheet.lineHeight(SMALL_SIZE) + Sheet.lineHeight(NOTE_SIZE));
        sheet.block(field.label(), sheet.left(), sheet.width(), face, SMALL_SIZE,
                palette.muted());
        sheet.block(field.value(), sheet.left(), sheet.width(), face, NOTE_SIZE,
                palette.text());
        sheet.down(PARAGRAPH_GAP);
    }

    /**
     * Returns the notes of the invoice — the subject of each, its text and whatever else
     * it carries — and marks them placed.
     *
     * @return the notes, in the order of the document
     */
    private List<Note> noteList() {
        List<Note> notes = new ArrayList<>();
        for (SemanticPath note : instances(SemanticPath.root(), "BG-1")) {
            SemanticPath subject = path(note, "BT-21");
            String text = inWords(cell(note, "BT-22"), subject);
            String code = placed.contains(subject) ? "" : cell(note, "BT-21");
            notes.add(new Note(code.isEmpty() ? "" : label(subject) + ": " + code, text,
                    List.copyOf(collect(note))));
        }
        return notes;
    }

    // ---------------------------------------------------------------- the money

    /**
     * Draws the totals: the sums of the document, the VAT of every breakdown, and the amount
     * due last and in bold. Under the block stands what the VAT is in words, as a paragraph of
     * the letter: the block is figures, and a sentence between them is a sentence to read past
     * on the way to the amount due.
     */
    private void totals() {
        List<Placement> displayed =
                carried(Placement.Position.TOTALS, List.of(SemanticPath.root()));
        List<Row> rows = totalRows(displayed);
        if (rows == null) {
            return;
        }
        List<String> sentences = vatSentences();
        float under = marked(displayed) ? displayedNoteHeight() : 0f;
        Fonts.Face face = sheet.fonts().regular();
        if (!sentences.isEmpty()) {
            under += SECTION_GAP;
            for (String sentence : sentences) {
                under += Sheet.measure(sentence, face, NOTE_SIZE, sheet.width())
                        + PARAGRAPH_GAP;
            }
        }
        drawTotals(rows, under);
        if (marked(displayed)) {
            displayedNote();
        }
        if (!sentences.isEmpty()) {
            sheet.down(SECTION_GAP);
            for (String sentence : sentences) {
                sheet.block(sentence, sheet.left(), sheet.width(), face, NOTE_SIZE,
                        palette.text());
                sheet.down(PARAGRAPH_GAP);
            }
        }
    }

    /**
     * Returns the rows of the totals — the sums of the document, the VAT of every breakdown,
     * the amount due, and the figures a template placed among them — and marks them placed.
     *
     * <p>Most invoices have one breakdown, and then two of its figures are numbers the block
     * has already: the taxable amount is the total without VAT, and the VAT total is the tax
     * of the breakdown. They are left out where they are the same number
     * ({@link Omission#REPEATED}), so that the block reads as a net total, its VAT and a gross
     * total. Where either differs, it is written: a wrong invoice has to look wrong. A sum
     * that is zero is left out ({@link Omission#ZERO_SUM}). A letter of everything writes all
     * of them.
     *
     * @param displayed the placements of the template among the totals
     * @return the rows, or {@code null} where the document states none of them
     */
    private List<Row> totalRows(List<Placement> displayed) {
        List<SemanticPath> documents = instances(SemanticPath.root(), "BG-22");
        List<SemanticPath> breakdown = instances(SemanticPath.root(), "BG-23");
        if (documents.isEmpty() && breakdown.isEmpty() && displayed.isEmpty()) {
            return null;
        }
        List<Row> rows = new ArrayList<>();
        List<SemanticPath> claims = instances(SemanticPath.root(), "BG-DEX-09");
        for (SemanticPath totals : documents) {
            for (String term : new String[] {"BT-106", "BT-107", "BT-108", "BT-109"}) {
                if (!(sumOnTheTable && "BT-106".equals(term))) {
                    row(rows, totals, term, false);
                }
            }
        }
        SemanticPath sums = breakdown.size() == 1 && documents.size() == 1
                && !letter.furtherDetails() ? documents.get(0) : null;
        boolean once = false;
        for (SemanticPath one : breakdown) {
            vatRow(rows, one, sums);
            once = sums != null && breakdownCurrency(one).equals(currency)
                    && sameNumber(content(path(one, "BT-117")), content(path(sums, "BT-110")));
        }
        for (SemanticPath totals : documents) {
            for (String term : new String[] {"BT-110", "BT-111", "BT-112", "BT-113",
                                             "BT-114"}) {
                if (once && "BT-110".equals(term)) {
                    cell(totals, term);
                } else {
                    row(rows, totals, term, false);
                }
            }
            for (SemanticPath claim : claims) {
                claim(rows, claim);
            }
            claims = List.of();
            row(rows, totals, "BT-115", true);
            for (Field field : disambiguate(collect(totals))) {
                rows.add(new Row(field.label(), field.value(), false, false));
            }
        }
        for (Placement placement : displayed) {
            rows.add(new Row(header(placement, false),
                    placedCell(SemanticPath.root(), placement), false, false));
        }
        return rows;
    }

    /**
     * Adds a claim of a third party the seller collects with this invoice (BG-DEX-09 of the
     * XRechnung extension): its amount among the totals, and under it what it is for.
     *
     * <p>The amount due of such an invoice is the total with VAT plus these claims, so a
     * block of totals without them is one a reader cannot add up. The row carries the
     * namespace of the extension as every value of an extension does, which is what keeps it
     * apart from the totals of the standard.
     */
    private void claim(List<Row> rows, SemanticPath claim) {
        SemanticPath path = path(claim, "BT-DEX-002");
        String value = cell(claim, "BT-DEX-002");
        if (!value.isEmpty()) {
            rows.add(new Row(label(path), amount(value), false, false));
        }
        List<String> what = new ArrayList<>();
        plain(what, path(claim, "BT-DEX-003"));
        plain(what, path(claim, "BT-DEX-001"));
        if (!what.isEmpty()) {
            rows.add(new Row(String.join(" · ", what), "", false, true));
        }
    }

    /**
     * Adds one row of the totals, where the document carries that term.
     *
     * <p>A figure without VAT and the figure with it are called the same thing by the
     * localization of the visualization, which keeps them apart by the table each of them
     * stands in; a block that lists them under one another cannot, so the word for it is
     * written behind the label whenever the language has one.
     *
     * <p>The amount a credit note closes with is not an amount the reader is asked to pay
     * but the one credited to them, and the row says so. It is BT-115 either way, and
     * nothing about the figure changes.
     */
    private void row(List<Row> rows, SemanticPath totals, String term, boolean due) {
        SemanticPath path = path(totals, term);
        if (!letter.furtherDetails() && sameNumber(content(path), "0")
                && Omission.of(path).filter(Omission.ZERO_SUM::equals).isPresent()) {
            withhold(path);
            return;
        }
        String value = cell(totals, term);
        if (value.isEmpty()) {
            return;
        }
        String name = "BT-115".equals(term) && creditNote()
                ? Word.AMOUNT_CREDITED.in(language)
                : labels.netOrGross(term).map(word -> label(path) + " " + word)
                        .orElseGet(() -> label(path));
        accountingCurrencyShown |= "BT-111".equals(term) && !currencyOf(term).isEmpty();
        currencyShown |= currencyOf(term).equals(currency) && !currency.isEmpty();
        rows.add(new Row(name, amount(value, currencyOf(term)), due, false));
    }

    /**
     * Tells whether the document is a credit note by its type, BT-3.
     *
     * @return whether the type code is one of {@link #CREDIT_NOTES}
     */
    private boolean creditNote() {
        return CREDIT_NOTES.contains(content(SemanticPath.of("/BT-3")));
    }

    /**
     * Tells whether the one who reads this letter is the one who pays what it states.
     *
     * <p>It is what a payment code needs, because the code asks its reader to pay into the
     * account beside it. A letter of an invoice is read by the buyer, who pays. A credit note
     * is the seller owing the buyer, and a self-billed invoice is read by the seller, who is
     * paid; neither is a letter whose reader should be handed a code. A document that names
     * no type is taken as the invoice it most likely is. The self-billed credit notes, 261
     * and 502, stay with the credit notes: the letter is addressed to the buyer whoever
     * issued it, and a code is drawn only where it is clear that its reader pays.
     *
     * @return whether the reader pays, by the type code BT-3
     */
    private boolean readerPays() {
        String type = content(SemanticPath.of("/BT-3"));
        return !CREDIT_NOTES.contains(type) && !SELF_BILLED.contains(type);
    }

    /**
     * Adds the row of one VAT breakdown: the tax, with its rate and the amount it was charged
     * on. What the category is stands under the block ({@link #vatSentences()}), and whatever
     * else a breakdown states goes where every value without a place of its own goes: the
     * block carries figures only.
     *
     * @param rows      the rows of the totals
     * @param breakdown the breakdown
     * @param sums      the totals of a document with this one breakdown, whose figures it may
     *                  repeat, or {@code null}
     */
    private void vatRow(List<Row> rows, SemanticPath breakdown, SemanticPath sums) {
        String on = taxable(breakdown);
        String tax = cell(breakdown, "BT-117");
        String in = breakdownCurrency(breakdown);
        // Without its figure a row that gave way on the taxable amount too would say nothing.
        if (sums != null && !tax.isEmpty() && in.equals(currency)
                && sameNumber(content(path(breakdown, "BT-116")),
                        content(path(sums, "BT-109")))) {
            on = "";
        }
        if (!on.isEmpty() || !tax.isEmpty()) {
            cell(breakdown, "BT-184");
            currencyShown |= !in.isEmpty() && in.equals(currency);
        }
        String rated = codeBehind(rated(breakdown), "BT-118", cell(breakdown, "BT-118"));
        rows.add(new Row(join(rated, on), amount(tax, in), false, false));
    }

    /** Returns the word VAT with the rate of a breakdown behind it. */
    private String rated(SemanticPath breakdown) {
        return join(Word.VAT.in(language), cell(breakdown, "BT-119"));
    }

    /** Returns what the VAT of a breakdown was charged on, or the empty string. */
    private String taxable(SemanticPath breakdown) {
        String base = cell(breakdown, "BT-116");
        return base.isEmpty() ? ""
                : Word.VAT_ON.in(language) + " " + amount(base, breakdownCurrency(breakdown));
    }

    /**
     * Returns what the VAT of the document is, in words, one sentence per breakdown that needs
     * one, and marks the category and the reason placed.
     *
     * <p>A rate above zero beside the word VAT is the standard rate and needs none. For every
     * other category the sentence carries its name, because for a reverse charge and for an
     * exemption that is a particular the invoice has to state. No label stands in front of it:
     * the word the register has for BT-120 is wrong over half of what stands there. A reverse
     * charge is not an exemption, and neither is a supply outside the scope of VAT. Where the
     * block has more than one row of VAT, the sentence says which of them it is about. Where
     * the reason contains the name, or the name the reason, the longer of the two stands alone.
     *
     * @return the sentences, in the order of the document
     */
    private List<String> vatSentences() {
        List<SemanticPath> breakdowns = instances(SemanticPath.root(), "BG-23");
        List<String> sentences = new ArrayList<>();
        for (SemanticPath breakdown : breakdowns) {
            String code = cell(breakdown, "BT-118");
            String name = codeName("BT-118", code);
            String reason = cell(breakdown, "BT-120");
            // Beside the reason in words its code is one for programs (Omission#TECHNICAL).
            String reasonCode = reason.isBlank() ? cell(breakdown, "BT-121") : "";
            if (standardRate(code, breakdown, "BT-119") && reason.isBlank()
                    && reasonCode.isEmpty()) {
                continue;
            }
            boolean alone = breakdowns.size() == 1;
            boolean known = nameOf("BT-118", code).isPresent();
            String said;
            if (name.isEmpty() || known && says(reason, name)) {
                said = reason.isBlank() ? reasonCode : reason;
            } else if (known && says(name, FULL_STOP.matcher(reason).replaceFirst(""))) {
                said = alone ? capitalized(name) : name;
            } else {
                said = (alone && known ? capitalized(name) : name)
                        + (reason.isBlank() ? "" : (alone ? ": " : ", ") + reason)
                        + (reasonCode.isEmpty() ? "" : " (" + reasonCode + ")");
            }
            if (!said.isBlank()) {
                sentences.add(alone ? said
                        : join(rated(breakdown), taxable(breakdown)) + ": " + said);
            }
        }
        return sentences;
    }

    /** Returns a text with a capital at its beginning. */
    private static String capitalized(String text) {
        int first = text.codePointAt(0);
        return Character.toString(Character.toTitleCase(first))
                + text.substring(Character.charCount(first));
    }

    /**
     * Tells whether a text carries some words one for one, whatever their case is and wherever
     * the lines of either break. A longer word that begins with the last of them is another
     * word. A text carries no words that are none.
     */
    private static boolean says(String text, String words) {
        String sought = WHITE_SPACE.matcher(words).replaceAll(" ").strip();
        return !sought.isEmpty() && Pattern.compile("(?<![\\p{L}\\p{N}])"
                        + Pattern.quote(sought) + "(?![\\p{L}\\p{N}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                .matcher(WHITE_SPACE.matcher(text).replaceAll(" ")).find();
    }

    /**
     * Returns the currency the figures of a breakdown are stated in: its own (BT-184) where an
     * edition lets it name one, and otherwise the currency of the document.
     */
    private String breakdownCurrency(SemanticPath breakdown) {
        String own = content(path(breakdown, "BT-184"));
        return own.isEmpty() ? currency : own;
    }

    /** Returns an amount with the currency of the document behind it. */
    private String amount(String value) {
        currencyShown |= !value.isEmpty() && !currency.isEmpty();
        return amount(value, currency);
    }

    /**
     * Returns an amount with a currency behind it.
     *
     * <p>The block of totals has no column header to carry a currency, so every row
     * carries its own — which is what lets the one row stated in another currency say so
     * where a table could not.
     *
     * @param value the figure, formatted
     * @param code  the currency code, empty where there is none to write
     * @return the text of the cell
     */
    private String amount(String value, String code) {
        return value.isEmpty() || code.isEmpty() ? value
                : value + " " + currencyShownAs(code);
    }

    /**
     * Draws the block of totals, narrow and against the right edge of the text.
     *
     * <p>The block is kept together where it fits on an empty page, for the reason a row of
     * a table is: a reader reads the sums as one thing, and a page break between the net
     * total and the amount due is a reader turning the page to find out what to pay. A
     * block too tall for a page of its own flows, and the amount due keeps the rule above
     * it either way. What stands under the block stays with it where a page can hold both.
     *
     * @param stated the rows
     * @param under  how tall the text under the block is
     */
    private void drawTotals(List<Row> stated, float under) {
        float width = Math.min(TOTALS_WIDTH, sheet.width());
        float x = sheet.right() - width;
        List<Row> rows = new ArrayList<>(stated.size());
        stated.forEach(row -> rows.add(inTheBlock(row, width)));
        sheet.down(SECTION_GAP);
        float block = 0;
        for (Row row : rows) {
            block += height(row, width);
        }
        if (block <= sheet.nextPageHeight()) {
            sheet.require(block + (block + under <= sheet.nextPageHeight() ? under : 0f));
        }
        Fonts.Face regular = sheet.fonts().regular();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float size = size(row);
            Fonts.Face face = row.due() ? sheet.fonts().bold() : regular;
            Ink ink = row.muted() ? palette.muted() : palette.text();
            // The last row of a block that flows is asked for together with the row above
            // it: the amount due alone at the top of a page, with the sums it follows from
            // on the page before, reads as a figure of whatever comes next.
            float widow = i == rows.size() - 2 ? height(rows.get(i + 1), width) : 0f;
            if (row.due()) {
                sheet.require(Sheet.lineHeight(size) + 6f);
                sheet.down(3f);
                sheet.rule(x, sheet.right(), sheet.y(), palette.rule());
                sheet.down(3f);
            }
            String figure = face.line(row.value());
            float value = face.width(figure, size);
            List<String> label = label(row, face, size, width - value - 10f);
            float height = label.size() * Sheet.lineHeight(size);
            sheet.require(height
                    + (height + widow <= sheet.nextPageHeight() ? widow : 0f));
            float top = sheet.y();
            for (int line = 0; line < label.size(); line++) {
                sheet.show(label.get(line), x, top - line * Sheet.lineHeight(size) - size,
                        face, size, ink);
            }
            sheet.show(figure, sheet.right() - value, top - size, face, size, ink);
            sheet.down(height + ROW_GAP);
        }
    }

    /**
     * Returns a row as the block has room for it. A figure stands at the right edge on one
     * line; a value that is a text — an extension may state one among the totals — would run
     * over its own label and out of the block, so it follows the label and wraps with it.
     */
    private Row inTheBlock(Row row, float width) {
        float size = size(row);
        Fonts.Face face = row.due() ? sheet.fonts().bold() : sheet.fonts().regular();
        float value = face.width(face.line(row.value()), size);
        boolean beside = value <= width / 2f
                || value + 10f + face.width(face.line(row.label()), size) <= width;
        return beside ? row
                : new Row(row.label() + ": " + row.value(), "", row.due(), row.muted());
    }

    /** Returns the type size a row of the totals is set in. */
    private static float size(Row row) {
        return row.due() ? DUE_SIZE : row.muted() ? SMALL_SIZE : TOTAL_SIZE;
    }

    /** Returns the lines the label of a row takes beside its figure. */
    private List<String> label(Row row, Fonts.Face face, float size, float width) {
        return Sheet.wrap(face.showable(row.label()), face, size, width);
    }

    /** Returns how tall a row of the totals is, the air under it and its rule included. */
    private float height(Row row, float width) {
        float size = size(row);
        Fonts.Face face = row.due() ? sheet.fonts().bold() : sheet.fonts().regular();
        float value = face.width(face.line(row.value()), size);
        return label(row, face, size, width - value - 10f).size() * Sheet.lineHeight(size)
                + ROW_GAP + (row.due() ? 6f : 0f);
    }

    /**
     * Draws the payment block: the terms, the payee where it is not the seller, the means of
     * payment by name, and the accounts the invoice names, an account identifier that is an
     * IBAN in groups of four. Where the payment code says less than the block, or could not
     * be drawn, the last row of the block says why.
     *
     * <p>An account is written whole before the next one begins. A reader pays from one
     * account, and an IBAN whose holder and whose bank stand three rows further down under
     * a number in their label is a reader reading indices rather than an invoice.
     *
     * <p>The block is written in parts, and each part is kept on one page where one page
     * could hold it: a bank account parted by a page break is the half of the letter that
     * has to be right. A block that runs onto the next page takes its heading with it,
     * because a page that opens with an IBAN and no word above it is a page that says
     * nothing about what the number is for.
     */
    private void payment() {
        List<List<Field>> parts = paymentParts();
        if (parts.isEmpty()) {
            return;
        }
        List<EpcQrCode.Remark> remarks = new ArrayList<>();
        EpcQrCode code = paymentCode(remarks);
        if (!remarks.isEmpty()) {
            List<String> said = new ArrayList<>();
            remarks.forEach(remark -> said.add(said(remark).in(language)));
            parts = new ArrayList<>(parts);
            parts.add(List.of(new Field("", Word.PAYMENT_CODE.in(language),
                    String.join("\n", said), false)));
        }
        drawPayment(parts, code);
    }

    /**
     * Returns the parts of the payment block — the terms, and per payment instruction the
     * means of payment and every account — with every label made unambiguous against the
     * whole block, and marks them placed.
     *
     * @return the parts, empty where the document states no payment details
     */
    private List<List<Field>> paymentParts() {
        List<List<Field>> parts = new ArrayList<>();
        List<Field> terms = new ArrayList<>();
        // BT-20 is the payment terms of the standard, and the localization of the
        // visualization names it by what a German invoice most often puts in it. Over a
        // sentence about when to pay, the name of the term is what a reader is looking for.
        add(terms, SemanticPath.of("/BT-20"), Word.PAYMENT_TERMS);
        // The 2026 edition gives the terms a group of their own, with the discounts and the
        // penalties behind the text.
        for (SemanticPath group : instances(SemanticPath.root(), "BG-33")) {
            String qualifier = groupQualifier(SemanticPath.root(), path(group, "BT-20"));
            named(terms, group, "BT-20", qualifier, Word.PAYMENT_TERMS);
            terms.addAll(qualified(collect(group), qualifier));
        }
        part(parts, terms);
        List<Field> payee = new ArrayList<>();
        payee().ifPresent(payee::add);
        part(parts, payee);
        for (SemanticPath instructions : instances(SemanticPath.root(), "BG-16")) {
            String qualifier = instructionQualifier(instructions);
            List<Field> means = new ArrayList<>();
            SemanticPath path = path(instructions, "BT-81");
            String code = read(path);
            if (!code.isEmpty()) {
                place(path, code);
                String name = codeName("BT-81", code);
                // A row that shows the name of the means is not a row about a code, so it
                // is not labelled as one.
                means.add(new Field("BT-81",
                        qualifier + (name.equals(code) ? label(path)
                                : Word.CODE_PAYMENT_MEANS.in(language)),
                        codeBehind(name, "BT-81", code), false));
            }
            part(parts, means);
            for (SemanticPath account : instances(instructions, "BG-17")) {
                List<Field> one = new ArrayList<>();
                account(one, instructions, account);
                part(parts, one);
            }
            part(parts, qualified(collect(instructions), qualifier));
        }
        return parts.isEmpty() ? parts : told(parts);
    }

    /**
     * Returns the party the payment goes to where the document names one beside the seller, as
     * one field with its identifiers, and marks it placed (BG-10).
     */
    private Optional<Field> payee() {
        SemanticPath payee = SemanticPath.group("/BG-10");
        List<String> parts = new ArrayList<>();
        plain(parts, path(payee, "BT-59"));
        identifier(parts, path(payee, "BT-60"), Word.FOOT_IDENTIFIER);
        identifier(parts, path(payee, "BT-61"), Word.FOOT_REGISTRATION);
        rest(parts, payee);
        return paragraph(Word.PAYEE, "BG-10", parts, " · ");
    }

    /**
     * Returns what names one of several payment instructions, ending in a middle dot, and
     * the empty string where the document states one instruction.
     *
     * <p>Every label and every caption of the payment block is qualified against the whole
     * block rather than against the instruction it stands under, because that is what a
     * reader sees: a letter that states two credit transfers of one account each carried
     * two rows called <i>IBAN</i> and a code that said which of them it paid into by
     * saying nothing. {@link #groupQualifier(SemanticPath, SemanticPath)} cannot see that
     * from inside an instruction — it names the groups <em>below</em> the prefix it is
     * given, and the accounts do not repeat there — so the instruction is named here.
     *
     * <p>BG-16 is 0..1 in every registry this build carries, so a document that states two
     * payment instructions is one the model refuses and no command of this tool accepts.
     * The qualification is written all the same, because a layout draws the document it is
     * handed rather than deciding what a document may say: it is handed one by a caller of
     * the library as well as by {@code esj render}, and a page that printed two rows called
     * <i>IBAN</i> under one code would be the worse answer to a document that is wrong. The
     * case a conformant document reaches is the other one — several BG-17 accounts under
     * one instruction — and there this returns the empty string and
     * {@link #groupQualifier(SemanticPath, SemanticPath)} numbers the accounts.
     *
     * @param instructions the instruction, index and all
     * @return the qualifier, ending in a middle dot, or the empty string
     */
    private String instructionQualifier(SemanticPath instructions) {
        if (instances(SemanticPath.root(), "BG-16").size() < 2
                || instructions.index().isEmpty()) {
            return "";
        }
        return Word.PAYMENT_INSTRUCTION.in(language) + " "
                + (instructions.index().orElseThrow().value() + 1) + " · ";
    }

    /** Returns fields under a qualifier, which is how a part of the block is told apart. */
    private static List<Field> qualified(List<Field> fields, String qualifier) {
        if (qualifier.isEmpty()) {
            return fields;
        }
        List<Field> named = new ArrayList<>(fields.size());
        for (Field field : fields) {
            named.add(field.renamed(qualifier + field.label()));
        }
        return named;
    }

    /** Adds a part of the payment block, where it has fields. */
    private static void part(List<List<Field>> parts, List<Field> fields) {
        if (!fields.isEmpty()) {
            parts.add(new ArrayList<>(fields));
        }
    }

    /**
     * Returns the parts of the payment block with every label that more than one field of
     * the whole block carries made unambiguous.
     *
     * <p>A label is ambiguous against the block a reader sees rather than against the part
     * it happens to stand in, so the parts are told apart as one list and cut into parts
     * again afterwards.
     *
     * @param parts the parts
     * @return the parts, with their labels made unambiguous
     */
    private List<List<Field>> told(List<List<Field>> parts) {
        List<Field> all = new ArrayList<>();
        parts.forEach(all::addAll);
        List<Field> shown = disambiguate(all);
        List<List<Field>> cut = new ArrayList<>(parts.size());
        int at = 0;
        for (List<Field> part : parts) {
            cut.add(List.copyOf(shown.subList(at, at + part.size())));
            at += part.size();
        }
        return cut;
    }

    /**
     * Draws the payment block: the heading, then every part whole where a page can hold
     * it, with the heading repeated at the top of every page the block runs onto.
     *
     * @param parts the parts of the block
     * @param code  the code beside it, or {@code null} for none
     */
    private void drawPayment(List<List<Field>> parts, EpcQrCode code) {
        float aside = code == null ? 0f : CODE_SIDE + CODE_GAP;
        float width = sheet.width() - aside;
        float narrow = valueRoom(width);
        float beside = code == null ? 0f : codeHeight(code);
        float whole = 0;
        for (List<Field> part : parts) {
            whole += definitionsHeight(part, width, narrow);
        }
        float first = definitionsHeight(parts.get(0), width, narrow);
        section(Word.PAYMENT,
                follows(Math.max(whole, beside), Math.max(first, beside)));
        sheet.onNewPage(() -> heading(Word.PAYMENT));
        if (code != null) {
            // The section above kept the code with its heading where a page could hold
            // the two. A first part taller than a whole page is the case where it could
            // not, and there the code goes to the top of the next page with the heading
            // rather than over the foot of this one.
            sheet.require(beside);
        }
        int page = sheet.pages();
        float foot = sheet.y() - beside;
        try {
            if (code != null) {
                drawCode(code);
            }
            for (List<Field> part : parts) {
                float height = definitionsHeight(part, width,
                        roomBeside(code, page, foot, narrow, aside));
                if (height + headingHeight() <= sheet.nextPageHeight()) {
                    sheet.require(height);
                }
                // One field at a time, because how far a value may run is a question
                // about where the field lands: the rows that stand beside the code stop
                // short of it, the rows under it and every row of a later page run to the
                // right margin. The columns themselves do not move.
                for (Field field : part) {
                    definitions(List.of(field), sheet.left(), width,
                            roomBeside(code, page, foot, narrow, aside));
                }
            }
        } finally {
            sheet.onNewPage(null);
        }
        // The code is furniture beside the block rather than a row of it, so the cursor
        // knows nothing about it: a block of four rows beside a code of thirty
        // millimetres would let the next section begin over the code. Where the block
        // ended above the code and on the same page, the cursor is taken to its foot.
        if (code != null && sheet.pages() == page && sheet.y() > foot) {
            sheet.down(sheet.y() - foot);
        }
    }

    /**
     * Returns how far a value of the payment block may run where the cursor stands now.
     *
     * <p>The code is drawn at the right of the block and is as tall as it is: a value
     * beside it stops short of it, and a value under it — or on a page the code is not on
     * — runs on to the right margin, which is what an account holder of a long name needs
     * in order to stay on one line. The label column and the place the values begin at
     * are the same in both, so the block reads as one block.
     *
     * @param code   the code drawn beside the block, or {@code null} where none is
     * @param page   the page the code was drawn on
     * @param foot   the y the code ends at on that page
     * @param narrow the room a value has beside the code
     * @param aside  what the code and the air before it take
     * @return the room a value has here
     */
    private float roomBeside(EpcQrCode code, int page, float foot, float narrow,
                             float aside) {
        if (code != null && sheet.pages() == page && sheet.y() > foot) {
            return narrow;
        }
        return narrow + aside;
    }

    /**
     * Returns the code of the credit transfer this document states, or {@code null} where
     * the letter draws none.
     *
     * <p>An element the guideline holds to a length is written to that length, and the
     * payment block says so: what the code carries is then a little less than what the
     * letter prints, and a reader who compares the two is told why rather than left to
     * wonder.
     *
     * <p>A letter whose reader does not pay gets none, whatever the template asks and
     * whatever account the document states ({@link #readerPays()}). The code asks its reader
     * to transfer the amount to the account beside it: under a credit note that is the buyer
     * asked to pay what they are owed, and under a self-billed invoice the seller asked to
     * pay into their own account. The payment block itself is printed as the document
     * states it. {@link EpcQrCode#of(SemanticDocument)} does not know what a document type
     * is and does not need to: what a letter asks its reader to do is the letter's decision.
     *
     * @param remarks takes what the block has to say about a difference of the code, or about
     *                its absence
     */
    private EpcQrCode paymentCode(List<EpcQrCode.Remark> remarks) {
        if (!letter.paymentCode() || !readerPays()) {
            return null;
        }
        EpcQrCode.Decision decision = EpcQrCode.decide(document);
        EpcQrCode code = decision.code().orElse(null);
        remarks.addAll(code != null ? code.remarks()
                : decision.withheld().map(List::of).orElse(List.of()));
        return code;
    }

    /** Returns what the payment block says about a difference of the code, or its absence. */
    private static Word said(EpcQrCode.Remark remark) {
        return switch (remark) {
            case BENEFICIARY_CUT -> Word.PAYMENT_CODE_NAME_CUT;
            case REMITTANCE_REPLACED -> Word.PAYMENT_CODE_REMITTANCE_REPLACED;
            case BIC_LEFT_OUT -> Word.PAYMENT_CODE_BIC_LEFT_OUT;
            case NAME_NOT_WRITABLE -> Word.PAYMENT_CODE_NAME_NOT_WRITABLE;
            case REMITTANCE_NOT_WRITABLE -> Word.PAYMENT_CODE_REMITTANCE_NOT_WRITABLE;
            case NUMBER_NOT_WRITABLE -> Word.PAYMENT_CODE_NUMBER_NOT_WRITABLE;
        };
    }

    /**
     * Returns the lines of the caption under the code: the name and number of the account it
     * pays into, and the name a reader knows the code by.
     *
     * <p>A letter that prints three accounts and one code has to say which of them the
     * code is for, and it says it in the words the block above already numbers them in.
     * Where the block numbers none, the code beside the account data explains itself and
     * carries no caption.
     *
     * @param code the code
     * @return the lines, none where the block numbers neither instructions nor accounts
     */
    private List<String> captionLines(EpcQrCode code) {
        String which = instructionQualifier(code.instruction())
                + groupQualifier(code.instruction(), path(code.account(), "BT-84"));
        if (which.isEmpty()) {
            return List.of();
        }
        Fonts.Face face = sheet.fonts().regular();
        return Sheet.wrap(face.showable(which + Word.PAYMENT_CODE.in(language)), face,
                FOOT_SIZE, CODE_SIDE);
    }

    /**
     * Returns how tall a code stands, with the caption under it where it has one.
     *
     * @param code the code
     * @return the height, in points
     */
    private float codeHeight(EpcQrCode code) {
        int lines = captionLines(code).size();
        return lines == 0 ? CODE_SIDE
                : CODE_SIDE + CODE_CAPTION_GAP + lines * Sheet.lineHeight(FOOT_SIZE);
    }

    /**
     * Draws the payment code at the right of the payment block and the caption under it
     * where it has one, and leaves the cursor where it found it: the account data is set in
     * the width beside the code and runs on under it at the full width of the page.
     *
     * <p>The modules are filled squares of the page rather than a picture. The colour is
     * black whatever a template's palette says, because what has to be read here is not a
     * heading but a symbol, and a scanner reads it off the contrast.
     *
     * @param code the code
     */
    private void drawCode(EpcQrCode code) {
        float left = sheet.right() - CODE_SIDE;
        float top = sheet.y();
        float module = CODE_SIDE / (code.modules() + 2f * EpcQrCode.QUIET_ZONE);
        float quiet = module * EpcQrCode.QUIET_ZONE;
        sheet.fillGrid(left + quiet, top - quiet, module, code.cells(), Ink.BLACK);
        Fonts.Face face = sheet.fonts().regular();
        float baseline = top - CODE_SIDE - CODE_CAPTION_GAP - FOOT_SIZE;
        for (String line : captionLines(code)) {
            sheet.show(line, left + (CODE_SIDE - face.width(line, FOOT_SIZE)) / 2f,
                    baseline, face, FOOT_SIZE, palette.muted());
            baseline -= Sheet.lineHeight(FOOT_SIZE);
        }
    }

    /**
     * Adds one account of a payment instruction to the payment block: the identifier, the
     * bank and the holder, in the order a reader copies them, and then whatever else that
     * account carries.
     *
     * <p>The three are labelled in the words a letter uses rather than in the words the
     * register uses. <i>Payment account identifier</i> beside a figure written in groups of
     * four is the register describing an IBAN to somebody who is looking at one.
     */
    private void account(List<Field> fields, SemanticPath instructions, SemanticPath account) {
        String qualifier = instructionQualifier(instructions)
                + groupQualifier(instructions, path(account, "BT-84"));
        SemanticPath identifier = path(account, "BT-84");
        String value = read(identifier);
        if (!value.isEmpty()) {
            place(identifier, value);
            fields.add(new Field("BT-84",
                    qualifier + (isIban(value) ? Word.ACCOUNT_IBAN.in(language)
                            : label(identifier)),
                    grouped(value), false));
        }
        named(fields, account, "BT-86", qualifier, Word.ACCOUNT_BIC);
        named(fields, account, "BT-85", qualifier, Word.ACCOUNT_HOLDER);
        fields.addAll(qualified(collect(account), qualifier));
    }

    /** Adds a term of a group under the word a letter calls it by, and places it. */
    private void named(List<Field> fields, SemanticPath group, String term,
                       String qualifier, Word word) {
        SemanticPath path = path(group, term);
        String value = read(path);
        if (value.isEmpty()) {
            return;
        }
        place(path, value);
        fields.add(new Field(term, qualifier + word.in(language), value, false));
    }

    /**
     * Returns an account identifier in groups of four where it is an IBAN, and as it
     * stands where it is anything else.
     *
     * <p>An IBAN is written in groups of four on paper and nowhere else, which is why the
     * grouping happens here and not in {@link Formats}: it is how a reader reads one back
     * to somebody on the telephone. The shape is the one an IBAN has — two letters, two
     * digits and at most thirty more letters or digits — so a domestic account number is
     * left alone.
     *
     * @param value the account identifier
     * @return the text to show
     */
    static String grouped(String value) {
        if (!isIban(value)) {
            return value;
        }
        StringBuilder text = new StringBuilder(value.length() + value.length() / IBAN_GROUP);
        for (int i = 0; i < value.length(); i++) {
            if (i > 0 && i % IBAN_GROUP == 0) {
                text.append(' ');
            }
            text.append(value.charAt(i));
        }
        return text.toString();
    }

    /** Tells whether an account identifier is written the way an IBAN is written. */
    private static boolean isIban(String value) {
        if (value.length() < 5 || value.length() > 34) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = i < 2 ? c >= 'A' && c <= 'Z'
                    : i < 4 ? c >= '0' && c <= '9'
                    : c >= '0' && c <= '9' || c >= 'A' && c <= 'Z';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- the foot of the letter

    /**
     * Collects the sender's own business details into the three columns of the letter
     * foot: who and where, how to reach them, and what the registers say.
     *
     * @return the columns, empty where the seller states nothing
     */
    private List<List<String>> foot() {
        SemanticPath seller = SemanticPath.group("/BG-4");
        SemanticPath address = child(seller, "BG-5");
        SemanticPath contact = child(seller, "BG-6");
        List<String> who = new ArrayList<>();
        for (String term : new String[] {"BT-27", "BT-28"}) {
            plain(who, path(seller, term));
        }
        for (String term : new String[] {"BT-35", "BT-36", "BT-162"}) {
            plain(who, path(address, term));
        }
        SemanticPath post = path(address, "BT-38");
        SemanticPath city = path(address, "BT-37");
        String town = join(read(post), read(city));
        if (!town.isEmpty()) {
            place(post, read(post));
            place(city, read(city));
            who.add(town);
        }
        plain(who, path(address, "BT-39"));
        SemanticPath country = path(address, "BT-40");
        String code = read(country);
        if (!code.isEmpty()) {
            place(country, code);
            who.add(codeBehind(codeName("BT-40", code), "BT-40", code));
        }
        List<String> reach = new ArrayList<>();
        // The contact point, a telephone number, an e-mail address and an electronic
        // address say what they are where they stand — under one another, in the column
        // beside the sender's address — and a label in front of one is a word taking the
        // width of the value. The contact point heads the column, which is where a letter
        // names the person or the office to ask.
        for (String term : new String[] {"BT-41", "BT-42", "BT-43"}) {
            unlabelled(reach, path(contact, term));
        }
        unlabelled(reach, path(seller, "BT-34"));
        List<String> registers = new ArrayList<>();
        identifier(registers, path(seller, "BT-30"), Word.FOOT_REGISTRATION);
        for (SemanticPath identifier : sellerIdentifiers(seller)) {
            identifier(registers, identifier, Word.FOOT_IDENTIFIER);
        }
        // The head data takes these two before the foot is collected, so they reach the
        // foot only where it did not: in the words the head would have used.
        identifier(registers, path(seller, "BT-31"), Word.VAT_IDENTIFIER);
        identifier(registers, path(seller, "BT-32"), Word.TAX_NUMBER);
        // What the sender has to state by law is a sentence they wrote themselves, and a
        // label in front of it would be this layout introducing it.
        unlabelled(registers, path(seller, "BT-33"));
        rest(registers, seller);
        List<List<String>> columns = new ArrayList<>();
        for (List<String> column : List.of(who, reach, registers)) {
            // A column nothing fills is no column: the ones after it move left, so a sender
            // who states no contact gets two columns rather than a gap in the middle.
            if (!column.isEmpty()) {
                columns.add(column);
            }
        }
        return columns;
    }

    /**
     * Returns the seller identifiers the document states, in its canonical order.
     *
     * <p>The standard lets a seller state several, so the document carries them under an
     * index and the foot cannot ask for them by one path.
     *
     * @param seller the seller group
     * @return the paths of the identifiers
     */
    private List<SemanticPath> sellerIdentifiers(SemanticPath seller) {
        List<SemanticPath> found = new ArrayList<>();
        for (SemanticPath path : under(document, seller)) {
            if ("BT-29".equals(path.term())) {
                found.add(path);
            }
        }
        return found;
    }

    /**
     * Adds everything else the seller states to the last column of the foot, under its
     * label and in the short form the foot writes: whatever of the seller no block of the
     * letter had a place for, in the canonical order of the document.
     *
     * @param column the column of the foot
     * @param seller the seller group
     */
    private void rest(List<String> column, SemanticPath seller) {
        for (SemanticPath path : under(document, seller)) {
            if (!path.equals(seller)) {
                footLine(column, path, qualifiedLabel(seller, path) + ": ");
            }
        }
    }

    /** Adds the value at a path to a column as it stands, and marks it placed. */
    private void plain(List<String> column, SemanticPath path) {
        String value = read(path);
        if (!value.isEmpty()) {
            place(path, value);
            column.add(value);
        }
    }

    /**
     * Adds the value at a path to a column with nothing in front of it, and marks it
     * placed. It is for the values of a letter foot that say what they are: a contact
     * point, a telephone number, an electronic address, the line of legal information a
     * sender writes there.
     */
    private void unlabelled(List<String> column, SemanticPath path) {
        footLine(column, path, "");
    }

    /**
     * Adds an identifier to a column of the foot, the value first and behind it what kind
     * of identifier it is: the code of the scheme the document states it in —
     * {@code 4399901000018 (0088)} — or, where the document states none, the word of this
     * layout for it — {@code HRB 12345 (Registernummer)}.
     *
     * <p>A value the head of the letter already carries is left out: the VAT identifier
     * and the tax number stand in the reference line, or in the information block where
     * the template asked for that one, and a foot that repeated them would print the same
     * fact twice on one page.
     *
     * @param column the column of the foot
     * @param path   the path of the identifier
     * @param word   what the identifier is, for one stated without a scheme
     */
    private void identifier(List<String> column, SemanticPath path, Word word) {
        Optional<SemanticValue> value = document.value(path);
        if (value.isEmpty() || placed.contains(path)) {
            return;
        }
        String shown = shown(path, value.get());
        if (shown.isEmpty()) {
            return;
        }
        String scheme = value.get().scheme();
        place(path, shown);
        column.add(shown + " (" + (scheme == null ? word.in(language) : scheme) + ")");
    }

    /**
     * Adds one line of the letter foot: what stands before the value, and the value in the
     * short form the foot writes.
     *
     * <p>Three columns of a letter foot are the narrowest text on the page, and the labels
     * of the register are written for a block of definitions rather than for them. So the
     * value comes first and an identification scheme is written as the code it is —
     * {@code invoices@example.invalid (EM)}.
     *
     * @param column the column of the foot
     * @param path   the path of the value
     * @param before what stands in front of the value, ending in its own punctuation
     */
    private void footLine(List<String> column, SemanticPath path, String before) {
        Optional<SemanticValue> value = document.value(path);
        if (value.isEmpty() || placed.contains(path)) {
            return;
        }
        String shown = shown(path, value.get());
        if (shown.isEmpty()) {
            return;
        }
        String scheme = value.get().scheme();
        place(path, shown);
        column.add(before + shown + (scheme == null ? "" : " (" + scheme + ")"));
    }

    /**
     * Reserves the foot of the first page for the sender's own business details, and
     * writes them there.
     *
     * <p>They are printed matter rather than a block of the letter. A business letter
     * carries them in the foot of its first page — that is where a reader looks for them,
     * and a letter that runs over pages would otherwise carry them on the page a reader
     * reads last. So they are measured before the page is filled, the page reserves what
     * they need at its foot ({@link Sheet#reserveAtFoot(float)}), and the text of the
     * letter stops above them. Nothing of the letter is ever written over them, and a
     * sender who states more of them gets a shorter first page rather than a line of the
     * invoice on its own foot.
     *
     * <p>The pages after the first carry the page footer alone, as a letter does.
     *
     * <p>A foot the page cannot give the room for is not a foot. The details of a sender
     * that states pages of legal information would stand over the letter rather than under
     * it, so where they need more than {@link Sheet#roomAtFoot()} they are written behind
     * the payment block instead, exactly as where the template sends them there
     * ({@link #sellerDetails()}). Nothing is dropped either way.
     *
     * <p>A template whose letterhead prints the details has neither
     * ({@link LetterOptions.SellerDetails#NONE}), unless the letter was asked for everything.
     */
    private void footOfTheFirstPage() {
        if (letter.sellerDetails() == LetterOptions.SellerDetails.NONE
                && !letter.furtherDetails()) {
            behindThePayment = nameAndAddress();
            return;
        }
        List<List<String>> columns = foot();
        float height = footHeight(columns);
        if (letter.sellerDetails() == LetterOptions.SellerDetails.FOOTER
                && height > 0 && height <= sheet.roomAtFoot()) {
            drawFoot(columns, sheet.reserveAtFoot(height), height);
            return;
        }
        behindThePayment = columns;
    }

    /**
     * Returns what a letter says of the seller behind its payment block where the letterhead
     * prints the details: nothing, or one line with the name and the whole address.
     *
     * <p>Both are particulars of an invoice, so they do not depend on what somebody had
     * printed on the paper. The line over the address field carries them, and then they stand
     * on the page and are marked placed here. It does not where the letter has no address
     * field, where the line was too long for it, and where the address has a second or a third
     * address line, which the line over the address field has no room for.
     *
     * @return the line, or an empty list where the page has the name and the address already
     */
    private List<List<String>> nameAndAddress() {
        SemanticPath seller = SemanticPath.group("/BG-4");
        SemanticPath address = child(seller, "BG-5");
        if (senderLineWhole && read(path(address, "BT-36")).isEmpty()
                && read(path(address, "BT-162")).isEmpty()) {
            for (SemanticPath path : List.of(path(seller, "BT-27"), path(address, "BT-35"),
                    path(address, "BT-38"), path(address, "BT-37"))) {
                place(path, read(path));
            }
            if (abroad()) {
                codeName("BT-40", cell(address, "BT-40"));
            }
            return List.of();
        }
        List<String> line = new ArrayList<>();
        plain(line, path(seller, "BT-27"));
        address(line, address, "BT-35", "BT-36", "BT-162", "BT-38", "BT-37", "BT-39",
                "BT-40");
        return line.isEmpty() ? List.of() : List.of(line);
    }

    /**
     * Writes what the foot of the first page does not carry of the sender under a heading of
     * its own: what a column of the foot lists is one paragraph here.
     */
    private void sellerDetails() {
        List<String> paragraphs = new ArrayList<>(behindThePayment.size());
        behindThePayment.forEach(part -> paragraphs.add(String.join(" · ", part)));
        listed(Word.SELLER, paragraphs);
    }

    /** Writes the supporting documents of the invoice (BG-24) as a list at its end. */
    private void attachments() {
        listed(Word.ATTACHMENTS, attachmentList());
    }

    /**
     * Returns one line per supporting document, and marks them placed: its number, what it is
     * called, where it is, and the facts of the file the document embeds.
     *
     * @return the lines, in the order of the document
     */
    private List<String> attachmentList() {
        List<String> written = new ArrayList<>();
        for (SemanticPath supporting : instances(SemanticPath.root(), "BG-24")) {
            // Software that has one name for a file writes it as the reference, as the
            // description and as the file name, and one is enough to read.
            List<String> stated = new ArrayList<>();
            for (String term : new String[] {"BT-122", "BT-123", "BT-124"}) {
                plain(stated, path(supporting, term));
            }
            List<String> parts = new ArrayList<>(new LinkedHashSet<>(stated));
            SemanticPath file = path(supporting, "BT-125");
            document.value(file).filter(value -> placed.add(file)).ifPresent(value ->
                    parts.add(attachment(value, stated)));
            rest(parts, supporting);
            written.add(String.join(" · ", parts));
        }
        return written;
    }

    /** Draws a section of paragraphs, each whole on one page where a page could hold it. */
    private void listed(Word heading, List<String> paragraphs) {
        if (paragraphs.isEmpty()) {
            return;
        }
        Fonts.Face face = sheet.fonts().regular();
        float whole = 0;
        for (String paragraph : paragraphs) {
            whole += Sheet.measure(paragraph, face, FIELD_SIZE, sheet.width()) + LIST_GAP;
        }
        section(heading, follows(whole,
                Sheet.measure(paragraphs.get(0), face, FIELD_SIZE, sheet.width())));
        for (String paragraph : paragraphs) {
            float height = Sheet.measure(paragraph, face, FIELD_SIZE, sheet.width());
            if (height <= sheet.nextPageHeight()) {
                sheet.require(height);
            }
            sheet.block(paragraph, sheet.left(), sheet.width(), face, FIELD_SIZE,
                    palette.text());
            sheet.down(LIST_GAP);
        }
    }

    /** Writes the seller's tax representative under the totals, where the document has one. */
    private void taxRepresentative() {
        representative().ifPresent(field -> {
            sheet.down(SECTION_GAP);
            captioned(field);
        });
    }

    /**
     * Returns how tall the foot of the letter turns out: the tallest of its columns, the
     * rule over them, the air under that rule and the air over it that keeps the text of
     * the page off it.
     *
     * @param columns the columns, as {@link #foot()} collected them
     * @return the height, or zero where there is no foot to write
     */
    private float footHeight(List<List<String>> columns) {
        if (columns.isEmpty()) {
            return 0;
        }
        float width = footColumnWidth(columns.size());
        Fonts.Face face = sheet.fonts().regular();
        float height = 0;
        for (List<String> column : columns) {
            float used = 0;
            for (String line : column) {
                used += Sheet.measure(line, face, FOOT_SIZE, width);
            }
            height = Math.max(height, used);
        }
        return height == 0 ? 0
                : height + Sheet.RULE_HEIGHT + FOOT_BAND_GAP + FOOT_AIR;
    }

    /** Returns how wide one column of the letter foot is. */
    private float footColumnWidth(int columns) {
        return (sheet.width() - (columns - 1) * FOOT_GAP) / columns;
    }

    /**
     * Draws the columns of the letter foot in the band reserved for them, under a rule.
     *
     * <p>They are set in the text colour and not in the grey of a label, and a size a
     * reader reads: the foot of a letter carries the address a payment is sent to and the
     * register a company is entered in, and those are read off paper, off a scan and by
     * somebody who is not looking for them.
     *
     * @param columns the columns, as {@link #foot()} collected them
     * @param floor   the y the band stands on
     * @param height  how tall the band is
     */
    private void drawFoot(List<List<String>> columns, float floor, float height) {
        float width = footColumnWidth(columns.size());
        Fonts.Face face = sheet.fonts().regular();
        float rule = floor + height - FOOT_AIR;
        sheet.rule(sheet.left(), sheet.right(), rule, palette.rule());
        float top = rule - FOOT_BAND_GAP;
        for (int i = 0; i < columns.size(); i++) {
            float x = sheet.left() + i * (width + FOOT_GAP);
            float y = top;
            for (String line : columns.get(i)) {
                y -= sheet.blockAt(line, x, y, width, face, FOOT_SIZE, palette.text());
            }
        }
    }

    /**
     * The closing section. A letter asked for further details lists the codes it wrote by
     * name, each once, and every value it has no place of its own for, with its label and its
     * path. Any other letter has the section only where it would lose something without it: a
     * code whose name did not reach the page, and a value neither placed nor on the list of
     * {@link Omission}.
     */
    private void furtherDetails() {
        leaveOut();
        List<Field> listed = codeRows();
        List<Field> rest = disambiguate(remainingFields());
        if (rest.isEmpty() && listed.isEmpty()) {
            return;
        }
        float whole = definitionsHeight(listed, sheet.width())
                + definitionsHeight(rest, sheet.width());
        section(Word.FURTHER_DETAILS, follows(whole, whole));
        if (!listed.isEmpty()) {
            definitions(listed, sheet.left(), sheet.width());
        }
        if (!rest.isEmpty()) {
            definitions(rest, sheet.left(), sheet.width());
        }
    }

    /** A letter names the owners of extension data only where it was asked for everything. */
    @Override
    boolean namesExtensionData() {
        return letter.furtherDetails();
    }

    /**
     * Returns the rows that list a code with its name: every code of the page where further
     * details were asked for and the codes do not stand beside their names already, and
     * otherwise the ones whose name stands nowhere on the page.
     */
    private List<Field> codeRows() {
        List<Field> rows = new ArrayList<>();
        boolean all = letter.furtherDetails() && !letter.codes();
        for (Map.Entry<String, Field> code : codes.entrySet()) {
            if (all || !named.contains(code.getKey())) {
                rows.add(code.getValue());
            }
        }
        return rows;
    }

    /**
     * Takes the values on the list of {@link Omission} out of what the closing section would
     * print, and notes the ones that stand nowhere on the pages. It does nothing where
     * further details were asked for.
     */
    private void leaveOut() {
        if (letter.furtherDetails()) {
            return;
        }
        for (SemanticPath path : document.values().keySet()) {
            if (placed.contains(path) && !withheld.contains(path)) {
                continue;
            }
            (replaced.contains(path) ? Optional.of(Omission.REPLACED) : Omission.of(path))
                    .filter(group -> group.reason().isPresent() || repeated(path))
                    .ifPresent(group -> {
                        placed.add(path);
                        group.reason().ifPresent(
                                reason -> notPrinted.add(new NotPrinted(path, reason)));
                    });
        }
    }

    /**
     * Takes a value on the list of {@link Omission} out of its block, where the block is drawn
     * and everything else of its group is collected there. {@link #leaveOut()} reports it.
     */
    private void withhold(SemanticPath path) {
        if (document.value(path).isPresent() && placed.add(path)) {
            withheld.add(path);
        }
    }

    /**
     * Tells whether the page shows a value that is left out without a word in another place.
     * The price base quantity is decided where its line is written ({@link #priceOfOne}), and
     * the figures of the totals where the block is ({@link #totalRows}); one that comes this
     * far says something its block does not.
     */
    private boolean repeated(SemanticPath path) {
        return switch (path.term()) {
            case "BT-5" -> currencyShown;
            case "BT-6" -> accountingCurrencyShown;
            default -> false;
        };
    }

    /**
     * Returns how much of a section has to stand on the page its heading stands on.
     *
     * <p>A section that a page could hold whole begins on the page it fits on, or on a
     * fresh one — two rows of it at the foot of a page and the rest overleaf is a section
     * broken for nothing. A section taller than a page has to break somewhere, and then
     * what is asked for beside the heading is as much of it as can be promised: the part
     * the caller names, or the two field lines that keep a heading from standing alone.
     *
     * @param whole how tall the whole section is, its heading not counted
     * @param least how much of it has to follow the heading where the whole cannot
     * @return the height to require beside the heading
     */
    private float follows(float whole, float least) {
        if (whole + headingHeight() <= sheet.nextPageHeight()) {
            return whole;
        }
        return least + headingHeight() <= sheet.nextPageHeight() ? least
                : Sheet.lineHeight(FIELD_SIZE) * 2;
    }

    /**
     * Draws labels and the values beside them at a place of the page, without touching the
     * cursor and without a page break, which is what a block beside the address field is.
     *
     * @param fields     the fields
     * @param x          where the block starts
     * @param top        the top of the block
     * @param width      how wide it is
     * @param labelShare how much of that width the label takes
     * @param size       the type size
     * @return how tall the block turned out
     */
    private float fieldsAt(List<Field> fields, float x, float top, float width,
                           float labelShare, float size) {
        float labelWidth = width * labelShare;
        float valueX = x + labelWidth + LABEL_GAP;
        float valueWidth = width - labelWidth - LABEL_GAP;
        float lineHeight = Sheet.lineHeight(size);
        Fonts.Face face = sheet.fonts().regular();
        float drawn = 0;
        for (Field field : fields) {
            List<String> label =
                    Sheet.wrap(face.showable(field.label()), face, size, labelWidth);
            List<String> value =
                    Sheet.wrap(face.showable(field.value()), face, size, valueWidth);
            for (int i = 0; i < label.size(); i++) {
                sheet.show(label.get(i), x, top - drawn - i * lineHeight - size, face, size,
                        palette.muted());
            }
            for (int i = 0; i < value.size(); i++) {
                sheet.show(value.get(i), valueX, top - drawn - i * lineHeight - size, face,
                        size, palette.text());
            }
            drawn += Math.max(label.size(), value.size()) * lineHeight + 1f;
        }
        return drawn;
    }

    /**
     * One cell of the reference line.
     *
     * @param field what stands in it
     * @param span  how many columns it takes
     */
    private record Cell(Field field, int span) {
    }

    /**
     * One row of the block of totals.
     *
     * @param label what the row is called
     * @param value the figure, with the currency of the document behind it
     * @param due   whether this is the amount due, which closes the block
     * @param muted whether the row is a remark under the row above it
     */
    record Row(String label, String value, boolean due, boolean muted) {
    }

    /**
     * One note of the invoice.
     *
     * @param subject the subject code under its label, or the empty string for none
     * @param text    the text of the note, or the empty string for none
     * @param rest    whatever else the note carries
     */
    record Note(String subject, String text, List<Field> rest) {
    }

    /**
     * Everything the letter shows, collected in the order the letter collects it and drawn
     * nowhere: what {@link InvoiceText} writes. It is the letter without its paper — no
     * address field to fit, no foot to measure, no payment code — so every value the
     * letter would place somewhere has a place here, and what is left over is under
     * {@link #rest()} exactly as under the closing heading of the letter. What the letter
     * writes as a captioned paragraph under its title is one of the reference fields here.
     *
     * @param seller     the sender's own details, in the columns of the letter foot
     * @param recipient  the lines of the recipient, as the address field writes them
     * @param title      the type of the document by name and its number
     * @param preceding  the line under the title naming the invoices referred to, or empty
     * @param reference  the number, the dates and the references of the reference line
     * @param notes      the notes of the invoice
     * @param lines      the table of invoice lines, or {@code null}
     * @param allowances the table of allowances on the document level, or {@code null}
     * @param charges    the table of charges on the document level, or {@code null}
     * @param totals     the rows of the totals, or {@code null}
     * @param vat        what the VAT is in words, one sentence per breakdown that needs one
     * @param representative the seller's tax representative, or {@code null}
     * @param payment    the parts of the payment block
     * @param attachments the supporting documents, one line each
     * @param codes      the codes the closing section lists, each once
     * @param rest       every value that section prints, under its label and path
     * @param notPrinted the values left out that stand nowhere in the text
     */
    record Model(List<List<String>> seller, List<String> recipient, String title,
                 String preceding, List<Field> reference, List<Note> notes, LineTable lines,
                 AdjustmentTable allowances, AdjustmentTable charges, List<Row> totals,
                 List<String> vat, Field representative, List<List<Field>> payment,
                 List<String> attachments, List<Field> codes, List<Field> rest,
                 List<NotPrinted> notPrinted) {
    }
}
