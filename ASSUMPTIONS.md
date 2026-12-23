# Assumptions

This emulator is unofficial. It is not an AGT system and it is not certified.

Where the YAML transcription differs from the gazette PDF, the PDF wins. Where the AGT partner portal differs from the PDF, the default wire shape follows the portal and the decree shape is still accepted on input when a switch says so. The portal pages could not be re-read in this run: the site returned a bot-detection redirect. Portal behaviour below is taken from the task notes and earlier portal readings.

## Sign rule for E16 and E17

Annex I says each line carries only one of `debitAmount` or `creditAmount` (gazette page 19171). It does not print a worked credit-note example, and sections 4.1.5 and 5.5.5, which the error tables point to, are not in this gazette issue. The PDF therefore does not show which amount field a credit note must use.

Configuration `agt.emulator.e16.mode`:

- `credits-below-debits` (default): a credit note fails E16 unless the sum of credits is strictly below the sum of debits. Any other document fails E17 unless the sum of credits is strictly above the sum of debits.
- `credits-above-debits`: the two comparisons are inverted.
- `off`: neither check runs.

`agt.emulator.e16.zero-is-absent=true` treats a zero amount as absent.

## Other choices

- HTTP Basic is on by default. The existing billing client sends `Username` and `Password` headers, so those are accepted as well.
- Signature length 256 is not enforced. RSA keys must be at least 2048 bits. JWS `typ` may be `JOSE`, `JWT`, or absent.
- `listarSeries` is signed over `taxRegistrationNumber` only. The decree prints `documentNo`, which is not an input of that service (gazette page 19186).
- `solicitarSerie` success defaults to an object with `resultCode` and `seriesFEResult`, which the billing client expects. The decree types the 200 body as the integer `resultCode` (gazette page 19185).
- Call errors for `obterEstado`, `listarFacturas`, `consultarFactura`, `listarSeries` and `validarDocumento` are the flat object `{errorCode, errorDescription}`. The decree names that object `errorEntry`. `registarFactura` and `solicitarSerie` failures use `errorList` items with `idError` and `descriptionError`.
- While validation is pending, `obterEstado` returns HTTP 200 and `resultCode` 8. `agt.emulator.e96-while-processing=true` returns HTTP 422 and E96 instead.
- Poll interval defaults to 2 seconds before E97. The rate limit defaults to 10 calls per minute before E98.
- `unitPrice` / `unitPriceBase` follow the portal order by default (`agt.emulator.unit-price-order=portal`). `decree` swaps the comparison.
- `GF` is accepted unless `agt.emulator.strict=true`. The decree document-type list has no `GF`.
- `documentStatus` `N` and `C` are the portal values. Lenient mode also accepts the decree values `S`, `A` and `R`.
- `listarFacturas` returns documents issued by the caller or received by the caller. The decree describes the service as invoices received (gazette page 19180).
- Portuguese error texts are the emulator's own wording. The live portal texts were not available.
- `/sigt/fe/ws/v1` answers the same seven services as `/sigt/fe/v1`.
