package com.example.MSPTest;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class PlaywrightResponse {

	private String status;
	private String message;
	private String browserType;
	private String pageTitle;
	private String pageUrl;
	private Object scriptResult;
	private String screenshot;
	private String pageContent;
	private LocalDateTime startDateTime;
	private LocalDateTime endDateTime;
	private String totalTimeTaken;
}
