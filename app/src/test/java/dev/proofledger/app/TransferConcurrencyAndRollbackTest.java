package dev.proofledger.app;

import com.jayway.jsonpath.JsonPath;
import dev.proofledger.app.repository.TransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransferConcurrencyAndRollbackTest {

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

    @AfterEach
    void cleanUpSharedDatabase() {
        jdbc.sql("delete from ledger_entries").update();
        jdbc.sql("delete from transfers").update();
        jdbc.sql("delete from accounts").update();
    }

    @Autowired
    private JdbcClient jdbc;

    @MockitoSpyBean
    private TransferRepository transferRepository;

    @Test
    void concurrentDuplicateRetryPostsExactlyOnce() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        String key = "race-" + UUID.randomUUID();
        String body = transferBody(source, destination, 1000);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                Callable<MvcResult> task = () -> {
                    start.await();
                    return perform(post("/api/v1/transfers")
                                    .header("Idempotency-Key", key)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn();
                };
                futures.add(pool.submit(task));
            }
            start.countDown();
            int created = 0;
            int replayed = 0;
            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get();
                int status = result.getResponse().getStatus();
                assertTrue(status == 201 || status == 200 || status == 409,
                        "unexpected status " + status + " body " + result.getResponse().getContentAsString());
                String responseBody = result.getResponse().getContentAsString();
                if (status == 201) {
                    created++;
                } else if (status == 200) {
                    replayed++;
                    assertEquals(Boolean.TRUE, JsonPath.read(responseBody, "$.replayed"));
                }
            }
            assertTrue(created + replayed >= 1);
            assertEquals(1, created, "exactly one request must create the transfer");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, count("select count(*) from transfers where idempotency_key = ?", key));
        assertEquals(9000, balanceOf(source));
        assertEquals(1000, balanceOf(destination));
        perform(get("/api/v1/integrity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
    }

    @Test
    void failedTransferRollsBackTransferAndEntries() throws Exception {
        long source = createAccount("Source", "KES", 10000);
        long destination = createAccount("Destination", "KES", 0);
        String key = "rollback-" + UUID.randomUUID();

        reset(transferRepository);
        doThrow(new RuntimeException("simulated write failure")).when(transferRepository)
                .insert(anyString(), anyLong(), anyLong(), anyString(), anyLong(), any(), any());

        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isInternalServerError());

        reset(transferRepository);
        assertEquals(0, count("select count(*) from transfers where idempotency_key = ?", key));
        assertEquals(0, count("select count(*) from ledger_entries where account_id in (?, ?)", source, destination));
        assertEquals(10000, balanceOf(source));
        assertEquals(0, balanceOf(destination));

        // A retry with the same key after the failed attempt posts once.
        perform(post("/api/v1/transfers")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(source, destination, 1000)))
                .andExpect(status().isCreated());
        assertEquals(9000, balanceOf(source));
        assertEquals(1000, balanceOf(destination));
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
        return balances.get(0).longValue();
    }

    private long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }

    private static String transferBody(long source, long destination, long amount) {
        return "{\"sourceAccountId\":" + source + ",\"destinationAccountId\":" + destination
                + ",\"amountMinor\":" + amount + "}";
    }
}
