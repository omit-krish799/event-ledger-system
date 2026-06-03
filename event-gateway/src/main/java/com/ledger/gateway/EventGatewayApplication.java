package com.ledger.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
public class EventGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(EventGatewayApplication.class, args);
	}


    // Add this bean definition so Spring can autowire it cleanly
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
