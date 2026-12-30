package io.github.abdelhakjaafari.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;

/** Calls the running application over HTTP, with a real PostgreSQL, Kafka and Redis. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class MoneyTransferTests {

    private static final String PASSWORD = "a-long-password";
    private static final ParameterizedTypeReference<Map<String, Object>> OBJECT = new ParameterizedTypeReference<>() {
    };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
    };

    record Customer(UUID id, String token, UUID account) {
    }

    @Autowired
    Environment environment;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    KafkaTemplate<String, String> kafka;
    @Autowired
    KafkaContainer kafkaContainer;

    RestClient http;
    String admin;

    @BeforeEach
    void connect() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                })
                .build();
        admin = login("admin@example.com", "local-admin-password");
    }

    @Test
    void movesMoneyAndNotifiesBothPeople() {
        Customer sara = customer("100.00");
        Customer omar = customer("0");

        assertThat(send(sara, omar, "30.25", "rent").getStatusCode().value()).isEqualTo(201);

        assertThat(balance(sara)).isEqualByComparingTo("69.75");
        assertThat(balance(omar)).isEqualByComparingTo("30.25");
        assertThat(history(omar)).singleElement()
                .satisfies(entry -> assertThat(entry.get("amount").toString()).isEqualTo("30.25"));
        waitUntil(() -> notifications(sara).equals(List.of("You sent 30.25 MAD"))
                && notifications(omar).equals(List.of("You received 30.25 MAD")));
    }

    @Test
    void clickingSendTenTimesMovesTheMoneyOnce() throws Exception {
        Customer sara = customer("100.00");
        Customer omar = customer("0");

        List<ResponseEntity<Map<String, Object>>> answers = atTheSameTime(10, i -> send(sara, omar, "40", "same-key"));

        assertThat(answers).extracting(answer -> answer.getStatusCode().value())
                .containsOnlyOnce(201).containsOnly(200, 201);
        assertThat(answers).extracting(answer -> answer.getBody().get("id")).containsOnly(answers.getFirst().getBody().get("id"));
        assertThat(balance(sara)).isEqualByComparingTo("60");
        assertThat(balance(omar)).isEqualByComparingTo("40");
    }

    @Test
    void simultaneousTransfersNeverSpendMoreThanTheBalance() throws Exception {
        Customer sara = customer("100.00");
        Customer omar = customer("0");

        List<Integer> statuses = atTheSameTime(20, i -> send(sara, omar, "10", "key-" + i).getStatusCode().value());

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(10);
        assertThat(statuses).filteredOn(status -> status == 422).hasSize(10);
        assertThat(balance(sara)).isEqualByComparingTo("0");
        assertThat(balance(omar)).isEqualByComparingTo("100");
    }

    @Test
    void oppositeTransfersDoNotBlockEachOther() throws Exception {
        Customer sara = customer("500.00");
        Customer omar = customer("500.00");

        List<Integer> statuses = atTheSameTime(40, i -> (i % 2 == 0 ? send(sara, omar, "7", "key-" + i)
                : send(omar, sara, "3", "key-" + i)).getStatusCode().value());

        assertThat(statuses).containsOnly(201);
        assertThat(balance(sara)).isEqualByComparingTo("420");
        assertThat(balance(omar)).isEqualByComparingTo("580");
        assertThat(balance(sara)).isEqualByComparingTo(ledgerTotal(sara));
        assertThat(balance(omar)).isEqualByComparingTo(ledgerTotal(omar));
    }

    @Test
    void refusesTheSameKeyForADifferentTransfer() {
        Customer sara = customer("100.00");
        Customer omar = customer("0");
        send(sara, omar, "10", "key");

        assertThat(send(sara, omar, "20", "key").getStatusCode().value()).isEqualTo(409);
        assertThat(balance(sara)).isEqualByComparingTo("90");
    }

    @Test
    void protectsOtherPeoplesAccounts() {
        Customer sara = customer("100.00");
        Customer thief = customer("0");
        Map<String, Object> theft = Map.of("fromAccountId", sara.account(), "toAccountId", thief.account(), "amount", 50);

        assertThat(post("/api/transfers", thief.token(), "key", theft).getStatusCode().value()).isEqualTo(404);
        assertThat(status("/api/accounts/" + sara.account() + "/entries", thief.token())).isEqualTo(404);
        assertThat(post("/api/admin/accounts/" + thief.account() + "/deposits", thief.token(), null,
                Map.of("amount", 1000)).getStatusCode().value()).isEqualTo(403);
        assertThat(status("/api/accounts", null)).isEqualTo(401);
        assertThat(balance(sara)).isEqualByComparingTo("100");
        assertThat(balance(thief)).isEqualByComparingTo("0");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "0.001"})
    void refusesInvalidAmounts(String amount) {
        Customer sara = customer("100.00");
        Customer omar = customer("0");

        assertThat(send(sara, omar, amount, "key").getStatusCode().value()).isEqualTo(400);
        assertThat(balance(sara)).isEqualByComparingTo("100");
    }

    @Test
    void refusesDifferentCurrencies() {
        Customer sara = customer("100.00");
        Customer omar = customer("0");
        UUID euros = openAccount(omar.token(), "EUR");

        assertThat(post("/api/transfers", sara.token(), "key",
                Map.of("fromAccountId", sara.account(), "toAccountId", euros, "amount", 10)).getStatusCode().value())
                .isEqualTo(422);
    }

    @Test
    void saysWhichFieldIsWrong() {
        assertThat(post("/api/auth/register", null, null, Map.of("email", "sara@example.com", "password", "short"))
                .getBody().get("detail").toString()).startsWith("password:");
    }

    @Test
    void blocksPasswordGuessing() {
        String email = UUID.randomUUID() + "@example.com";
        register(email);
        for (int i = 0; i < 5; i++) {
            assertThat(tryLogin(email, "wrong-password").getStatusCode().value()).isEqualTo(401);
        }
        assertThat(tryLogin(email, PASSWORD).getStatusCode().value()).isEqualTo(429);
    }

    @Test
    void ignoresAMessageThatArrivesTwice() throws Exception {
        Customer sara = customer("100.00");
        Customer omar = customer("0");
        send(sara, omar, "5", "key");
        waitUntil(() -> notifications(omar).size() == 1);

        String message = jdbc.sql("select payload from outbox_event where event_key = ?")
                .param(sara.account().toString()).query(String.class).single();
        kafka.send("transfers.completed", sara.account().toString(), message).get();
        send(sara, omar, "6", "second key");

        // Same key, same partition: once the later message is handled, the copy has been handled too.
        waitUntil(() -> notifications(omar).contains("You received 6.00 MAD") || notifications(omar).contains("You received 6 MAD"));
        assertThat(notifications(omar)).hasSize(2);
    }

    @Test
    void keepsWorkingWhileKafkaIsDown() {
        Customer sara = customer("100.00");
        Customer omar = customer("0");
        var docker = kafkaContainer.getDockerClient();
        docker.pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        try {
            assertThat(send(sara, omar, "15", "key").getStatusCode().value()).isEqualTo(201);
            assertThat(balance(omar)).isEqualByComparingTo("15");
            assertThat(notifications(omar)).isEmpty();
        } finally {
            docker.unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }
        waitUntil(() -> notifications(omar).size() == 1);
    }

    private Customer customer(String money) {
        String email = UUID.randomUUID() + "@example.com";
        UUID id = register(email);
        String token = login(email, PASSWORD);
        UUID account = openAccount(token, "MAD");
        if (new BigDecimal(money).signum() > 0) {
            assertThat(post("/api/admin/accounts/" + account + "/deposits", admin, null, Map.of("amount", money))
                    .getStatusCode().value()).isEqualTo(200);
        }
        return new Customer(id, token, account);
    }

    private UUID register(String email) {
        return UUID.fromString(post("/api/auth/register", null, null, Map.of("email", email, "password", PASSWORD))
                .getBody().get("id").toString());
    }

    private ResponseEntity<Map<String, Object>> tryLogin(String email, String password) {
        return post("/api/auth/login", null, null, Map.of("email", email, "password", password));
    }

    private String login(String email, String password) {
        return tryLogin(email, password).getBody().get("accessToken").toString();
    }

    private UUID openAccount(String token, String currency) {
        return UUID.fromString(post("/api/accounts", token, null, Map.of("currency", currency)).getBody().get("id")
                .toString());
    }

    private ResponseEntity<Map<String, Object>> send(Customer from, Customer to, String amount, String key) {
        return post("/api/transfers", from.token(), key,
                Map.of("fromAccountId", from.account(), "toAccountId", to.account(), "amount", amount));
    }

    private ResponseEntity<Map<String, Object>> post(String path, String token, String key, Object body) {
        return http.post().uri(path).headers(headers -> {
            if (token != null) {
                headers.setBearerAuth(token);
            }
            if (key != null) {
                headers.set("Idempotency-Key", key);
            }
        }).body(body).retrieve().toEntity(OBJECT);
    }

    private List<Map<String, Object>> list(String path, String token) {
        return http.get().uri(path).headers(headers -> headers.setBearerAuth(token)).retrieve().body(LIST);
    }

    private int status(String path, String token) {
        return http.get().uri(path).headers(headers -> {
            if (token != null) {
                headers.setBearerAuth(token);
            }
        }).retrieve().toBodilessEntity().getStatusCode().value();
    }

    private BigDecimal balance(Customer customer) {
        return new BigDecimal(list("/api/accounts", customer.token()).getFirst().get("balance").toString());
    }

    private List<Map<String, Object>> history(Customer customer) {
        return list("/api/accounts/" + customer.account() + "/entries", customer.token());
    }

    private List<String> notifications(Customer customer) {
        return list("/api/notifications", customer.token()).stream().map(row -> row.get("message").toString()).toList();
    }

    private BigDecimal ledgerTotal(Customer customer) {
        return jdbc.sql("select sum(amount) from ledger_entry where account_id = ?").param(customer.account())
                .query(BigDecimal.class).single();
    }

    private interface Call<T> {
        T run(int index) throws Exception;
    }

    private static <T> List<T> atTheSameTime(int count, Call<T> call) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService threads = Executors.newFixedThreadPool(count)) {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                Callable<T> task = () -> {
                    start.await();
                    return call.run(index);
                };
                futures.add(threads.submit(task));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    private static void waitUntil(BooleanSupplier condition) {
        long end = System.nanoTime() + Duration.ofSeconds(40).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("still not true after 40 seconds").isLessThan(end);
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
