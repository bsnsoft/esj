/**
 * The complete check of an invoice, as {@code esj validate} runs it, for a program that
 * wants the answer without starting a process. A preview.
 *
 * <p>{@link de.bsnsoft.esj.check.InvoiceCheck} takes the bytes of an XML invoice, of a PDF
 * that carries one, or of an ESJ document. It runs the official artefacts of the profile the
 * invoice names, the structural layers of the ESJ specification and the native business
 * rules of EN 16931, and it looks for the values of the invoice on the pages of a PDF. The
 * {@link de.bsnsoft.esj.check.CheckResult} carries the verdict, the reasons a verdict is
 * indeterminate, the two facts about the core model and the profile, every finding and the
 * document that was read.
 *
 * <p>Input that is no invoice is refused with an
 * {@link de.bsnsoft.esj.check.InvoiceCheckException} whose
 * {@link de.bsnsoft.esj.check.InvoiceCheckException.Reason} says what it is. A bound of the
 * check is no refusal: the result then has no verdict and names the bound.
 *
 * <p>Untrusted input is best checked in a process of its own, with a hard heap limit;
 * {@code docs/deployment.md} says why and how.
 */
@Preview
package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
