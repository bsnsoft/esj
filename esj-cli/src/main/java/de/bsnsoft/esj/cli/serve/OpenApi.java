package de.bsnsoft.esj.cli.serve;

import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * The OpenAPI 3.1 description of the REST API, made from the tool table.
 *
 * <p>Every tool that reads a document is one operation, {@code POST /api/<tool>}, with its
 * parameters in the query, the document as the request body or named by {@code document},
 * and the {@code operationId} the tool's name, which is what an OpenAPI tool server client
 * such as Open WebUI offers a model. Uploading and downloading are operations for programs
 * and carry no {@code operationId}, so that such a client does not offer them to a model:
 * a model has no original bytes to upload, and a PDF is no answer for it to read.
 */
final class OpenApi {

    /** The statuses an operation of a tool may answer with beside 200. */
    private static final List<Outcome.Status> ERRORS = List.of(Outcome.Status.ARGUMENTS,
            Outcome.Status.FORBIDDEN, Outcome.Status.NOT_FOUND, Outcome.Status.TOO_LARGE,
            Outcome.Status.INPUT, Outcome.Status.INTERNAL, Outcome.Status.CRASHED,
            Outcome.Status.BUSY, Outcome.Status.LIMIT);

    private OpenApi() {
    }

    /**
     * Returns the description.
     *
     * @param calls  the calls of the HTTP front door
     * @param config the settings
     * @param token  whether the server asks for a token
     * @return the OpenAPI document
     */
    static Jv.Obj document(Calls calls, ServeConfig config, boolean token) {
        Jv.Builder paths = Jv.object();
        paths.put("/api/documents", Jv.object().put("post", upload(config)).build());
        paths.put("/api/artifacts/{id}", Jv.object().put("get", artifact()).build());
        for (Tools.Tool tool : calls.tools()) {
            if (tool.document()) {
                paths.put("/api/" + tool.name(), Jv.object()
                        .put("post", operation(tool, calls)).build());
            }
        }
        Jv.Builder document = Jv.object()
                .put("openapi", "3.1.0")
                .put("info", Jv.object()
                        .put("title", "esj")
                        .put("version", config.version())
                        .put("summary", "EN 16931 e-invoices through the semantic model.")
                        .put("description", "Validate, summarise, read, convert, render,"
                                + " extract and inspect EN 16931 e-invoices — UBL 2.1, CII D16B,"
                                + " ESJ and hybrid PDFs. Every call runs the esj command line"
                                + " tool as a process of its own. A document is the request"
                                + " body, or the id of an upload. HTTP statuses report the"
                                + " transport; the body of a 200 is the answer, a verdict"
                                + " included. Preview: this API may change in any minor"
                                + " release.")
                        .put("license", Jv.object().put("name", "Apache-2.0")
                                .put("identifier", "Apache-2.0").build())
                        .build())
                .put("paths", paths.build())
                .put("components", components(token));
        if (token) {
            document.put("security", Jv.array(List.of(Jv.object()
                    .put("bearer", Jv.array(List.of())).build())));
        }
        return document.build();
    }

    private static Jv.Obj operation(Tools.Tool tool, Calls calls) {
        List<Jv> parameters = new ArrayList<>();
        parameters.add(query(Tools.Param.text(Tools.DOCUMENT, "The id of an upload (POST"
                + " /api/documents) or of an artefact a call wrote. Give this, path, or the"
                + " document as the request body.", false)));
        if (calls.takesPaths()) {
            parameters.add(query(Tools.Param.text(Tools.PATH, "A file inside a directory the"
                    + " operator allowed (--allow-dir).", false)));
        }
        for (Tools.Param param : tool.params()) {
            parameters.add(query(param));
        }
        Jv.Builder responses = Jv.object()
                .put("200", Jv.object()
                        .put("description", "validate".equals(tool.name())
                                ? "The report of esj validate --output json, byte for byte."
                                : "The result.")
                        .put("content", Jv.object().put("application/json", Jv.object()
                                .put("schema", "validate".equals(tool.name())
                                        ? ref("ValidationReport")
                                        : Jv.object().put("type", "object").build())
                                .build()).build())
                        .build());
        for (Outcome.Status status : ERRORS) {
            responses.put(Integer.toString(status.http()), error(describe(status)));
        }
        return Jv.object()
                .put("operationId", tool.name())
                .put("summary", tool.title())
                .put("description", tool.description())
                .put("parameters", Jv.array(parameters))
                .put("requestBody", Jv.object()
                        .put("required", false)
                        .put("description", "The document: UBL, CII, ESJ or a PDF, as its"
                                + " bytes. A JSON object that names only parameters of this"
                                + " operation is taken as those parameters instead.")
                        .put("content", Jv.object().put("application/octet-stream", Jv.object()
                                .put("schema", Jv.object().put("type", "string")
                                        .put("contentMediaType", "application/octet-stream")
                                        .build())
                                .build()).build())
                        .build())
                .put("responses", responses.build())
                .build();
    }

    private static String describe(Outcome.Status status) {
        return switch (status) {
            case ARGUMENTS -> "The parameters do not fit the operation.";
            case FORBIDDEN -> "The path lies outside the allowed directories.";
            case NOT_FOUND -> "The upload or the file is not there, or has expired.";
            case TOO_LARGE -> "The document is larger than --max-upload.";
            case INPUT -> "The document could not be read, recognized or parsed, or needs a"
                    + " feature this version does not implement (exit codes 2 and 4).";
            case INTERNAL -> "An internal error (exit codes 5 and 6).";
            case CRASHED -> "The child process ended with a code outside the table.";
            case BUSY -> "Every child is busy and the queue is full, or the store is full;"
                    + " see Retry-After.";
            case LIMIT -> "No verdict: the child reached a resource bound or its deadline,"
                    + " or ran out of heap (exit codes 7 and 3).";
            default -> status.name();
        };
    }

    private static Jv query(Tools.Param param) {
        Jv.Builder parameter = Jv.object()
                .put("name", param.name())
                .put("in", "query")
                .put("required", param.required())
                .put("description", param.description())
                .put("schema", Schemas.property(param));
        if (param.type() == Tools.Type.STRINGS) {
            parameter.put("style", "form").put("explode", true);
        }
        return parameter.build();
    }

    private static Jv.Obj upload(ServeConfig config) {
        return Jv.object()
                .put("summary", "Upload a document")
                .put("description", "Stores a document for --ttl and returns its id, its"
                        + " SHA-256 and its length; at most " + config.maxUpload() + " bytes.")
                .put("requestBody", Jv.object()
                        .put("required", true)
                        .put("content", Jv.object().put("application/octet-stream", Jv.object()
                                .put("schema", Jv.object().put("type", "string")
                                        .put("contentMediaType", "application/octet-stream")
                                        .build())
                                .build()).build())
                        .build())
                .put("responses", Jv.object()
                        .put("201", Jv.object()
                                .put("description", "Stored.")
                                .put("content", Jv.object().put("application/json", Jv.object()
                                        .put("schema", ref("Upload")).build()).build())
                                .build())
                        .put("413", error("The document is larger than --max-upload."))
                        .put("503", error("The store is full; see Retry-After."))
                        .build())
                .build();
    }

    private static Jv.Obj artifact() {
        return Jv.object()
                .put("summary", "Download an artefact")
                .put("description", "A file a call wrote — a rendering, a report, a converted"
                        + " document — kept for --ttl.")
                .put("parameters", Jv.array(List.of(Jv.object()
                        .put("name", "id")
                        .put("in", "path")
                        .put("required", true)
                        .put("schema", Jv.object().put("type", "string")
                                .put("pattern", "^[0-9a-f]{32}$").build())
                        .build())))
                .put("responses", Jv.object()
                        .put("200", Jv.object()
                                .put("description", "The file.")
                                .put("content", Jv.object()
                                        .put("application/pdf", Jv.object().build())
                                        .put("text/html", Jv.object().build())
                                        .put("application/xml", Jv.object().build())
                                        .put("application/json", Jv.object().build())
                                        .build())
                                .build())
                        .put("404", error("No such artefact, or it has expired."))
                        .build())
                .build();
    }

    private static Jv.Obj error(String description) {
        return Jv.object()
                .put("description", description)
                .put("content", Jv.object().put("application/json", Jv.object()
                        .put("schema", ref("Error")).build()).build())
                .build();
    }

    private static Jv.Obj ref(String name) {
        return Jv.object().put("$ref", "#/components/schemas/" + name).build();
    }

    private static Jv.Obj components(boolean token) {
        Jv.Builder components = Jv.object().put("schemas", Jv.object()
                .put("Error", Jv.object()
                        .put("type", "object")
                        .put("required", Jv.array(List.of(Jv.of("error"), Jv.of("message"))))
                        .put("properties", Jv.object()
                                .put("error", Jv.object().put("type", "string").build())
                                .put("message", Jv.object().put("type", "string").build())
                                .put("exitCode", Jv.object().put("type",
                                        Jv.array(List.of(Jv.of("integer"), Jv.of("null"))))
                                        .build())
                                .put("answer", Jv.object()
                                        .put("description", "The answer to a file validate"
                                                + " refused, as in the result of validate.")
                                        .put("type", "object").build())
                                .build())
                        .build())
                .put("Upload", Jv.object()
                        .put("type", "object")
                        .put("required", Jv.array(List.of(Jv.of("id"), Jv.of("sha256"),
                                Jv.of("bytes"), Jv.of("expires"))))
                        .put("properties", Jv.object()
                                .put("id", Jv.object().put("type", "string").build())
                                .put("sha256", Jv.object().put("type", "string").build())
                                .put("bytes", Jv.object().put("type", "integer").build())
                                .put("expires", Jv.object().put("type", "string")
                                        .put("format", "date-time").build())
                                .build())
                        .build())
                .put("ValidationReport", validationReport())
                .put("AnswerText", Jv.object().put("type", "object")
                        .put("properties", Jv.object()
                                .put("de", Jv.object().put("type", "string").build())
                                .put("en", Jv.object().put("type", "string").build())
                                .build())
                        .build())
                .put("EsjChecks", esjChecks())
                .build());
        if (token) {
            components.put("securitySchemes", Jv.object().put("bearer", Jv.object()
                    .put("type", "http").put("scheme", "bearer").build()).build());
        }
        return components.build();
    }

    /** The members of a validation report a caller branches on; docs/cli.md has all of them. */
    private static Jv.Obj validationReport() {
        return Jv.object()
                .put("type", "object")
                .put("properties", Jv.object()
                        .put("verdict", Jv.object()
                                .put("type", nullable("string"))
                                .put("enum", Jv.array(List.of(Jv.of("VALID"), Jv.of("INVALID"),
                                        Jv.of("INDETERMINATE"), Jv.NULL)))
                                .build())
                        .put("conformance", Jv.object()
                                .put("description", "Whether the invoice meets the rules of"
                                        + " the core model of EN 16931, and the rules of the"
                                        + " profile it names; null where a limit stopped the"
                                        + " run. It never changes the verdict.")
                                .put("type", nullable("object"))
                                .put("properties", Jv.object()
                                        .put("core", Jv.object().put("enum", Jv.array(List.of(
                                                Jv.of("met"), Jv.of("violated"),
                                                Jv.of("not-decided")))).build())
                                        .put("profile", Jv.object()
                                                .put("type", "object")
                                                .put("properties", Jv.object()
                                                        .put("id", Jv.object().put("type",
                                                                nullable("string")).build())
                                                        .put("name", Jv.object().put("type",
                                                                nullable("string")).build())
                                                        .put("status", Jv.object().put("enum",
                                                                Jv.array(List.of(Jv.of("met"),
                                                                        Jv.of("violated"),
                                                                        Jv.of("not-decided"),
                                                                        Jv.of("none"))))
                                                                .build())
                                                        .build())
                                                .build())
                                        .build())
                                .build())
                        .put("answer", Jv.object()
                                .put("description", "The answer for the person who received"
                                        + " the invoice, derived from the verdict and the other"
                                        + " checks, in German (de) and English (en). It never"
                                        + " changes the verdict; docs/answer.md has the table."
                                        + " Absent where the file was refused; the refusal then"
                                        + " carries it.")
                                .put("type", "object")
                                .put("properties", Jv.object()
                                        .put("kind", Jv.object().put("enum", Jv.array(List.of(
                                                Jv.of("clear"), Jv.of("review"),
                                                Jv.of("correction"), Jv.of("do-not-pay"),
                                                Jv.of("no-invoice"), Jv.of("partial"))))
                                                .build())
                                        .put("headline", ref("AnswerText"))
                                        .put("points", Jv.object().put("type", "array")
                                                .put("description", "Money first: another"
                                                        + " account, amounts, tax, mandatory"
                                                        + " data, the rest. Every point has"
                                                        + " rule, the first of rules, and"
                                                        + " rules.")
                                                .build())
                                        .put("remarks", Jv.object().put("type", "array")
                                                .put("description", "Small differences between"
                                                        + " the pages and the data, a date or"
                                                        + " a rate, in the shape of a point."
                                                        + " They weigh nothing for the kind"
                                                        + " and are not counted in the"
                                                        + " headline.")
                                                .build())
                                        .put("details", Jv.object().put("type", "array")
                                                .put("items", ref("AnswerText")).build())
                                        .put("checked", ref("AnswerText"))
                                        .put("neverChecked", ref("AnswerText"))
                                        .build())
                                .build())
                        .put("checks", Jv.object()
                                .put("description", "Whether the values of the invoice stand"
                                        + " on the pages of the PDF; null where the document"
                                        + " is no PDF. It never changes the verdict.")
                                .put("oneOf", Jv.array(List.of(ref("EsjChecks"),
                                        Jv.object().put("type", "null").build())))
                                .build())
                        .build())
                .build();
    }

    private static Jv.Obj esjChecks() {
        Jv.Obj number = Jv.object().put("type", "number").build();
        Jv.Obj integer = Jv.object().put("type", "integer").build();
        Jv.Obj string = Jv.object().put("type", "string").build();
        Jv.Obj optional = Jv.object().put("type", nullable("string")).build();
        Jv.Obj box = Jv.object()
                .put("type", "object")
                .put("description", "In points of the page, from its lower left corner,"
                        + " before the page is turned.")
                .put("properties", Jv.object().put("left", number).put("bottom", number)
                        .put("right", number).put("top", number).build())
                .build();
        Jv.Obj occurrence = Jv.object()
                .put("type", "object")
                .put("properties", Jv.object()
                        .put("page", Jv.object().put("type", "integer").put("minimum", 1)
                                .build())
                        .put("text", string)
                        .put("boxes", list(box))
                        .build())
                .build();
        Jv.Obj reading = Jv.object()
                .put("type", "object")
                .put("description", "What the pages name in the place of a value that is not"
                        + " on them: a date in the form of the invoice, or an invoice number as"
                        + " the page writes it.")
                .put("properties", Jv.object()
                        .put("value", string)
                        .put("page", Jv.object().put("type", "integer").put("minimum", 1)
                                .build())
                        .put("text", string)
                        .put("boxes", list(box))
                        .build())
                .build();
        Jv.Obj days = Jv.object().put("type", nullable("integer")).build();
        Jv.Obj value = Jv.object()
                .put("type", "object")
                .put("properties", Jv.object()
                        .put("kind", names(Arrays.stream(PageCheck.Kind.values())
                                .map(PageCheck.Kind::id)))
                        .put("path", string)
                        .put("value", string)
                        .put("status", names(Arrays.stream(PageCheck.Status.values())
                                .map(PageCheck.Status::id)))
                        .put("reason", Jv.object().put("type", nullable("string"))
                                .put("enum", Jv.array(Stream.concat(Arrays.stream(
                                        PageCheck.Reason.values()).map(why -> Jv.of(why.id())),
                                        Stream.of(Jv.NULL)).toList()))
                                .build())
                        .put("count", integer)
                        .put("occurrences", list(occurrence))
                        .put("otherIbans", list(string))
                        .put("onPage", list(reading))
                        .put("days", days)
                        .put("pageDays", days)
                        .build())
                .build();
        Jv.Obj finding = Jv.object()
                .put("type", "object")
                .put("properties", Jv.object().put("code", string).put("severity", string)
                        .put("path", optional).put("message", string).build())
                .build();
        return Jv.object()
                .put("type", "object")
                .put("properties", Jv.object()
                        .put("status", names(Arrays.stream(PageCheckReport.Status.values())
                                .map(PageCheckReport.Status::id)))
                        .put("reason", optional)
                        .put("detail", optional)
                        .put("pages", integer)
                        .put("pagesRead", integer)
                        .put("values", list(value))
                        .put("findings", list(finding))
                        .build())
                .build();
    }

    private static Jv.Obj list(Jv.Obj items) {
        return Jv.object().put("type", "array").put("items", items).build();
    }

    private static Jv.Obj names(Stream<String> tokens) {
        return Jv.object().put("type", "string")
                .put("enum", Jv.array(tokens.map(Jv::of).toList())).build();
    }

    private static Jv nullable(String type) {
        return Jv.array(List.of(Jv.of(type), Jv.of("null")));
    }
}
