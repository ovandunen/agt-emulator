#!/usr/bin/env bash
set -euo pipefail
base="${AGT_BASE:-http://127.0.0.1:8080}"
curl -fsS -H 'Content-Type: application/json' \
  -d '{"taxRegistrationNumber":"5000000000","seriesCode":"FT2026A","seriesYear":2026,"documentType":"FT"}' \
  "$base/_emulator/series" >/dev/null
request="$(curl -fsS -H 'Content-Type: application/json' -d '{
  "schemaVersion":"2.0",
  "submissionUUID":"550e8400-e29b-41d4-a716-446655440000",
  "taxRegistrationNumber":"5000000000",
  "numberOfEntries":1,
  "documents":[{
    "documentNo":"FT FT2026A/1",
    "documentStatus":"N",
    "documentDate":"2026-12-23",
    "documentType":"FT",
    "customerTaxID":"5000000001",
    "customerCountry":"AO",
    "companyName":"Cliente",
    "lines":[{
      "lineNumber":1,
      "productCode":"P1",
      "productDescription":"Serviço",
      "quantity":1,
      "unitOfMeasure":"UN",
      "unitPrice":100,
      "unitPriceBase":100,
      "settlementAmount":0,
      "creditAmount":100,
      "taxes":[{"taxType":"IVA","taxCountryRegion":"AO","taxCode":"NOR","taxPercentage":14,"taxBase":100,"taxContribution":14.00}]
    }],
    "documentTotals":{"netTotal":100,"taxPayable":14.00,"grossTotal":114.00}
  }]
}' "$base/sigt/fe/v1/registarFactura")"
echo "$request"
id="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["requestID"])' <<<"$request")"
curl -fsS -H 'Content-Type: application/json' \
  -d "{\"taxRegistrationNumber\":\"5000000000\",\"submissionId\":\"abcde-12345678-1234\",\"requestID\":\"$id\"}" \
  "$base/sigt/fe/v1/obterEstado"
echo
