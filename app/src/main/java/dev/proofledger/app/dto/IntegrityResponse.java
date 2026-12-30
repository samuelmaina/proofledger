package dev.proofledger.app.dto;

import java.util.List;

public record IntegrityResponse(boolean ok, List<CurrencyTotal> totals, int accountsChecked,
                               int transfersChecked, List<String> problems) {
    public record CurrencyTotal(String currency, long totalOpeningBalanceMinor, long totalBalanceMinor) {
    }
}
