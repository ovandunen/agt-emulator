# Traceability

Gazette page = PDF page + 19162. This emulator is unofficial.

| Rule | Gazette | Test |
| --- | --- | --- |
| `registarFactura` 400 uses `errorList` with `idError` and `descriptionError` | 19176 | `FeServicesTest.registerRejectsStructureWithIdError` |
| `registarFactura` returns `requestID` | 19176 | `FeServicesTest.registerThenStateReturnsValidDocument` |
| Duplicate submission is rejected | 19166 | `FeServicesTest.registerRejectsDuplicateSubmission` |
| `obterEstado` document `errorList` uses `errorCode` and `errorDescription` | 19179 | `FeServicesTest.invalidTotalsBecomeDocumentErrorCode` |
| `obterEstado` call errors use `errorCode` / `errorDescription` | 19177–19178 | `FeServicesTest.stateUsesErrorCodeForCallAndDocumentErrors` |
| Other NIF is E95 | 19177 | `FeServicesTest.stateUsesErrorCodeForCallAndDocumentErrors` |
| Premature poll E97 and rate limit E98 | 19177–19178 | `FeServicesTest.forcedHttpErrorsCoverRateAndPrematureCodes` |
| `grossTotal` equals `netTotal` + `taxPayable` | 19174 | `FeServicesTest.invalidTotalsBecomeDocumentErrorCode` |
| One of `debitAmount` or `creditAmount`, and the configurable E16/E17 sign rule | 19171 | `FeServicesTest.creditNoteWithDebitAboveCreditIsAccepted`, `creditNoteWithCreditAboveDebitIsE16` |
| `listarFacturas` returns `documentResultCount` and `documentResultList` | 19181 | `FeServicesTest.listConsultSeriesAndBuyerAction` |
| `consultarFactura` returns `documents`; other NIF is E94 | 19181–19182 | `FeServicesTest.listConsultSeriesAndBuyerAction` |
| `solicitarSerie` 400 uses `idError`; inputs include `seriesCode` and `firstDocumentNumber` | 19184–19185 | `FeServicesTest.listConsultSeriesAndBuyerAction` |
| `listarSeries` returns `seriesResultCount` and `seriesInfo` | 19188 | `FeServicesTest.listConsultSeriesAndBuyerAction` |
| `validarDocumento` returns `confirmRejectResult` with `actionResultCode` and `documentStatusCode` | 19191–19192 | `FeServicesTest.listConsultSeriesAndBuyerAction` |
| Remaining documented call errors | 19180–19191 | `DocumentedErrorsTest` |
| RS256 signature compared with the signed fields | 19177 | `SignatureAndClockTest` |
