package io.github.abdelhakjaafari.transfer;

import org.springframework.boot.SpringApplication;

/** Starts the application with its own PostgreSQL, Kafka and Redis: mvn spring-boot:test-run */
public class TestMoneyTransferApplication {

    public static void main(String[] args) {
        SpringApplication.from(MoneyTransferApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
