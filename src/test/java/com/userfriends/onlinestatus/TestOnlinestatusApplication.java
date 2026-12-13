package com.userfriends.onlinestatus;

import org.springframework.boot.SpringApplication;

public class TestOnlinestatusApplication {

	public static void main(String[] args) {
		SpringApplication.from(OnlinestatusApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
