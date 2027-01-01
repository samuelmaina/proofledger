package dev.proofledger.app;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProofLedgerIntegrationTest {

    private static final long MAX = 1_000_000_000_000L;

    @Autowired
    private MockMvc mockMvc;

    private String authToken;

    @BeforeEach
    void loginForTests() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"proofledger-admin\"}"))
                .andExpect(status().isOk())
                .andReturn();
        authToken = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private ResultActions perform(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder.header("Authorization", "Bearer " + authToken));
    }

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    // FR-16
    @Test
    void adminRouteForwardsToIndex() throws Exception {
        for (String path : List.of("/admin", "/admin/")) {
            perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(forwardedUrl("/index.html"));
        }
    }

    // FR-01
    @Test
    void currenciesReturnsKesAndUsdWithTwoDecimals() throws Exception {
        perform(get("/api/v1/currencies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultCurrency").value("KES"))
                .andExpect(jsonPath("$.currencies.length()").value(2))
                .andExpect(jsonPath("$.currencies[0].code").value("KES"))
                .andExpect(jsonPath("$.currencies[0].decimals").value(2))
                .andExpect(jsonPath("$.currencies[1].code").value("USD"))
                .andExpect(jsonPath("$.currencies[1].decimals").value(2));
    }

    // FR-02
    @Test
    void createsAccountWithDefaultKesCurrency() throws Exception {
        perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ada Wallet\",\"openingBalanceMinor\":10000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ada Wallet"))
                .andExpect(jsonPath("$.currency").value("KES"))
                .andExpect(jsonPath("$.openingBalanceMinor").value(10000))
                .andExpect(jsonPath("$.balanceMinor").value(10000))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void createsUsdAccount() throws Exception {
        perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dollar\",\"currency\":\"USD\",\"openingBalanceMinor\":2500}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.balanceMinor").value(2500));
    }

    @Test
    void rejectsUnknownOrDisabledCurrencyOnAccountCreation() throws Exception {
        perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Euro\",\"currency\":\"EUR\",\"openingBalanceMinor\":100}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        perform(get("/api/v1/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void rejectsInvalidAccountInput() throws Exception {
        for (String body : List.of(
                "{\"name\":\"\",\"openingBalanceMinor\":100}",
                "{\"name\":\"   \",\"openingBalanceMinor\":100}",
                "{\"name\":\"" + "a".repeat(81) + "\",\"openingBalanceMinor\":100}",
                "{\"name\":\"Neg\",\"openingBalanceMinor\":-1}",
                "{\"name\":\"Big\",\"openingBalanceMinor\":" + (MAX + 1) + "}",
                "{\"name\":\"Frac\",\"openingBalanceMinor\":10.5}",
                "{\"name\":\"Text\",\"openingBalanceMinor\":\"abc\"}",
                "{\"name\":\"BadCurrency\",\"currency\":\"US\",\"openingBalanceMinor\":10}")) {
            perform(post("/api/v1/accounts")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        perform(get("/api/v1/accounts")).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void acceptsAccountNameOfExactlyEightyCharactersAfterTrim() throws Exception {
        perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  " + "a".repeat(80) + "  \",\"openingBalanceMinor\":0}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("a".repeat(80)));
    }

    // FR-03
    @Test
    void listsAccountsOrderedByIdAndFiltersByCurrency() throws Exception {
        long kes1 = createAccount("K1", "KES", 100);
        long usd1 = createAccount("U1", "USD", 200);
        long kes2 = createAccount("K2", "KES", 300);

        perform(get("/api/v1/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(kes1))
                .andExpect(jsonPath("$[1].id").value(usd1))
                .andExpect(jsonPath("$[2].id").value(kes2));

        perform(get("/api/v1/accounts").param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(usd1));

        perform(get("/api/v1/accounts").param("currency", "EUR"))
                .andExpect(status().isBadRequest());
    }

    // FR-04, FR-08
    @Test
    void sameCurrencyTransferAppendsTwoEntriesAndDerivesBalances() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        String key = uniqueKey();

        MvcResult result = perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 2500)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("KES"))
                .andExpect(jsonPath("$.amountMinor").value(2500))
                .andExpect(jsonPath("$.replayed").value(false))
                .andExpect(jsonPath("$.postings.length()").value(2))
                .andReturn();
        long id = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();

        String body = result.getResponse().getContentAsString();
        List<String> directions = JsonPath.read(body, "$.postings[*].direction");
        List<Number> accountIds = JsonPath.read(body, "$.postings[*].accountId");
        assertEquals(2, directions.size());
        for (int i = 0; i < 2; i++) {
            if ("DEBIT".equals(directions.get(i))) {
                assertEquals(destination, accountIds.get(i).longValue());
            } else {
                assertEquals("CREDIT", directions.get(i));
                assertEquals(source, accountIds.get(i).longValue());
            }
        }

        assertEquals(7500, balanceOf(source));
        assertEquals(2500, balanceOf(destination));

        perform(get("/api/v1/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].currency").value("KES"))
                .andExpect(jsonPath("$[0].postings").doesNotExist())
                .andExpect(jsonPath("$[0].replayed").doesNotExist());

        perform(get("/api/v1/transfers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postings.length()").value(2))
                .andExpect(jsonPath("$.replayed").value(false));
    }

    @Test
    void rejectsCrossCurrencyTransferAndChangesNothing() throws Exception {
        long kes = createAccount("Kes", "KES", 10000);
        long usd = createAccount("Usd", "USD", 0);

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(kes, usd, 1000)))
                .andExpect(status().isBadRequest());

        assertEquals(10000, balanceOf(kes));
        assertEquals(0, balanceOf(usd));
        assertEquals(0, transferCount());
    }

    @Test
    void rejectsInvalidTransferInput() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);

        long[] badAmounts = {0, -1, MAX + 1};
        for (long amount : badAmounts) {
            perform(post("/api/v1/transfers")
                            .header("Idempotency-Key", uniqueKey())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(transferBody(source, destination, amount)))
                    .andExpect(status().isBadRequest());
        }
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, source, 100)))
                .andExpect(status().isBadRequest());
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, 999999, 100)))
                .andExpect(status().isNotFound());
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceAccountId\":" + source + ",\"destinationAccountId\":" + destination
                                + ",\"amountMinor\":10.5}"))
                .andExpect(status().isBadRequest());
        perform(post("/api/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 100)))
                .andExpect(status().isBadRequest());
        for (String key : List.of("", "   ", "a".repeat(81))) {
            perform(post("/api/v1/transfers")
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(transferBody(source, destination, 100)))
                    .andExpect(status().isBadRequest());
        }
        perform(get("/api/v1/transfers/999999"))
                .andExpect(status().isNotFound());
        assertEquals(0, transferCount());
    }

    // FR-05
    @Test
    void rejectsOverdraftAndAllowsExactBalance() throws Exception {
        long source = createAccount("Source", "KES", 1000);
        long destination = createAccount("Destination", "KES", 0);

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 2000)))
                .andExpect(status().isUnprocessableEntity());
        assertEquals(1000, balanceOf(source));
        assertEquals(0, balanceOf(destination));

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated());
        assertEquals(0, balanceOf(source));
        assertEquals(1000, balanceOf(destination));
    }

    @Test
    void rejectsDestinationBalanceLimitAndAllowsExactLimit() throws Exception {
        long source = createAccount("Rich", "KES", 10000);
        long destination = createAccount("NearlyFull", "KES", MAX - 500);

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 501)))
                .andExpect(status().isUnprocessableEntity());
        assertEquals(MAX - 500, balanceOf(destination));

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 500)))
                .andExpect(status().isCreated());
        assertEquals(MAX, balanceOf(destination));
    }

    // FR-06
    @Test
    void replaysSameKeyAndSameRequestWithoutPostingTwice() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        String key = uniqueKey();

        MvcResult first = perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false))
                .andReturn();
        long firstId = ((Number) JsonPath.read(first.getResponse().getContentAsString(), "$.id")).longValue();

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.replayed").value(true))
                .andExpect(jsonPath("$.postings.length()").value(2));

        assertEquals(9000, balanceOf(source));
        assertEquals(1000, balanceOf(destination));
        assertEquals(1, transferCount());
        assertEquals(2, entryCount());

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false));
        assertEquals(2, transferCount());
    }

    @Test
    void rejectsSameKeyWithDifferentRequest() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        long other = createAccount("Other", "KES", 0);
        String key = uniqueKey();

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated());

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 2000)))
                .andExpect(status().isConflict());
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, other, 1000)))
                .andExpect(status().isConflict());

        assertEquals(9000, balanceOf(source));
        assertEquals(1000, balanceOf(destination));
        assertEquals(0, balanceOf(other));
        assertEquals(1, transferCount());
    }

    // FR-10
    @Test
    void integrityReconcilesPerCurrencyAndNeverCombinesCurrencies() throws Exception {
        long kesSource = createAccount("KesSource", "KES", 10000);
        long kesDest = createAccount("KesDest", "KES", 0);
        long usdSource = createAccount("UsdSource", "USD", 5000);
        long usdDest = createAccount("UsdDest", "USD", 0);

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(kesSource, kesDest, 2500)))
                .andExpect(status().isCreated());
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(usdSource, usdDest, 1000)))
                .andExpect(status().isCreated());

        perform(get("/api/v1/integrity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.accountsChecked").value(4))
                .andExpect(jsonPath("$.transfersChecked").value(2))
                .andExpect(jsonPath("$.problems").isEmpty())
                .andExpect(jsonPath("$.certificatesChecked").doesNotExist())
                .andExpect(jsonPath("$.totals.length()").value(2))
                .andExpect(jsonPath("$.totals[0].currency").value("KES"))
                .andExpect(jsonPath("$.totals[0].totalOpeningBalanceMinor").value(10000))
                .andExpect(jsonPath("$.totals[0].totalBalanceMinor").value(10000))
                .andExpect(jsonPath("$.totals[1].currency").value("USD"))
                .andExpect(jsonPath("$.totals[1].totalOpeningBalanceMinor").value(5000))
                .andExpect(jsonPath("$.totals[1].totalBalanceMinor").value(5000));
    }

    @Test
    void integrityReportsProblemWhenTotalsDoNotReconcile() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated());

        // Insert a transfer row with no ledger entries to simulate a bad ledger state.
        insertTransfer("bad-ledger-" + UUID.randomUUID(), source, destination, "KES", 100);

        perform(get("/api/v1/integrity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.problems").isNotEmpty());
    }

    // FR-08 append-only
    @Test
    void hasNoUpdateOrDeletePaths() throws Exception {
        long account = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        MvcResult result = perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", uniqueKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(account, destination, 100)))
                .andExpect(status().isCreated())
                .andReturn();
        long id = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();

        perform(delete("/api/v1/transfers/" + id)).andExpect(status().isMethodNotAllowed());
        perform(put("/api/v1/transfers/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
        perform(delete("/api/v1/accounts/" + account)).andExpect(status().isNotFound());
        perform(get("/api/v1/transfers/" + id + "/proof")).andExpect(status().isNotFound());
        perform(post("/api/v1/proofs/verify").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    // Database constraints
    @Test
    void databaseRejectsInvalidRows() {
        long account = insertAccount("Valid", "KES", 100);
        long other = insertAccount("Other", "KES", 0);
        long transferId = insertTransfer("valid-key", account, other, "KES", 100);
        var now = java.sql.Timestamp.from(Instant.now());

        assertRowRejected("insert into accounts (name, currency, opening_balance_minor, created_at, version) values ('x','KES',-1,?,0)", now);
        assertRowRejected("insert into accounts (name, currency, opening_balance_minor, created_at, version) values ('x','kes',1,?,0)", now);
        assertRowRejected("insert into accounts (name, currency, opening_balance_minor, created_at, version) values ('x','K1',1,?,0)", now);
        assertRowRejected("insert into transfers (idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at) values (?,?,?,?,?,?)", "zero-amount", account, other, "KES", 0L, now);
        assertRowRejected("insert into transfers (idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at) values (?,?,?,?,?,?)", "same-account", account, account, "KES", 10L, now);
        jdbc.sql("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)")
                .params(transferId, other, "DEBIT", 100L, "KES", now).update();
        assertRowRejected("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)", transferId, account, "DEBIT", 100L, "KES", now);
        assertRowRejected("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)", transferId, other, "OTHER", 100L, "KES", now);
        assertRowRejected("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)", transferId, account, "CREDIT", 0L, "KES", now);
    }

    private void assertRowRejected(String sql, Object... params) {
        TransactionTemplate nested = new TransactionTemplate(transactionManager);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        assertThrows(DataIntegrityViolationException.class,
                () -> nested.executeWithoutResult(status -> jdbc.sql(sql).params(params).update()));
    }

    @Test
    void databaseAcceptsValidEntryShape() {
        long source = insertAccount("Source", "KES", 100);
        long destination = insertAccount("Destination", "KES", 0);
        long transferId = insertTransfer("ok-key", source, destination, "KES", 100);
        jdbc.sql("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)")
                .params(transferId, destination, "DEBIT", 100L, "KES", java.sql.Timestamp.from(Instant.now())).update();
        jdbc.sql("insert into ledger_entries (transfer_id, account_id, direction, amount_minor, currency, created_at) values (?,?,?,?,?,?)")
                .params(transferId, source, "CREDIT", 100L, "KES", java.sql.Timestamp.from(Instant.now())).update();
        mockMvcExecution(() -> perform(get("/api/v1/integrity")).andExpect(jsonPath("$.ok").value(true)));
    }

    private void mockMvcExecution(ThrowingRunnable runnable) {
        try {
            runnable.run();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private long insertAccount(String name, String currency, long opening) {
        var kh = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.sql("insert into accounts (name, currency, opening_balance_minor, created_at, version) values (?,?,?,?,0)")
                .params(name, currency, opening, java.sql.Timestamp.from(Instant.now())).update(kh, "id");
        return kh.getKey().longValue();
    }

    private long insertTransfer(String key, long source, long destination, String currency, long amount) {
        var kh = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.sql("insert into transfers (idempotency_key, source_account_id, destination_account_id, currency, amount_minor, created_at) values (?,?,?,?,?,?)")
                .params(key, source, destination, currency, amount, java.sql.Timestamp.from(Instant.now())).update(kh, "id");
        return kh.getKey().longValue();
    }

    private long createAccount(String name, String currency, long opening) throws Exception {
        MvcResult result = perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"currency\":\"" + currency
                                + "\",\"openingBalanceMinor\":" + opening + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long balanceOf(long accountId) throws Exception {
        MvcResult result = perform(get("/api/v1/accounts")).andExpect(status().isOk()).andReturn();
        List<Number> balances = JsonPath.read(result.getResponse().getContentAsString(),
                "$[?(@.id == " + accountId + ")].balanceMinor");
        assertEquals(1, balances.size());
        return balances.get(0).longValue();
    }

    private long transferCount() throws Exception {
        MvcResult result = perform(get("/api/v1/transfers")).andExpect(status().isOk()).andReturn();
        List<?> list = JsonPath.read(result.getResponse().getContentAsString(), "$");
        return list.size();
    }

    private long entryCount() {
        return jdbc.sql("select count(*) from ledger_entries").query(Long.class).single();
    }

    private static String transferBody(long source, long destination, long amount) {
        return "{\"sourceAccountId\":" + source + ",\"destinationAccountId\":" + destination
                + ",\"amountMinor\":" + amount + "}";
    }

    private static String uniqueKey() {
        return "key-" + UUID.randomUUID();
    }
}
