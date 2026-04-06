package com.example.MSPTest;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.Geolocation;
import com.microsoft.playwright.options.SelectOption;
import com.microsoft.playwright.options.WaitForSelectorState;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.net.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
public class PlaywrightService {

	private Playwright playwright;
	private Browser browser;

	@PostConstruct
	public void init() {
		playwright = Playwright.create();
		browser = playwright.chromium().launch(
				new BrowserType.LaunchOptions().setHeadless(true));
		log.info("Playwright Chromium browser launched");
	}

	@PreDestroy
	public void destroy() {
		if (browser != null) browser.close();
		if (playwright != null) playwright.close();
		log.info("Playwright browser closed");
	}

	public PlaywrightResponse execute(Map<String, Object> request) {
		return executeOnBrowser(request);
	}

	public List<PlaywrightResponse> executeBatch(List<Map<String, Object>> requests) {
		List<PlaywrightResponse> results = new ArrayList<>();
		for (Map<String, Object> request : requests) {
			results.add(executeOnBrowser(request));
		}
		return results;
	}

	public List<RecordingResponse> executeRecording(List<Map<String, Object>> actions, List<String> browserTypes) {
		List<RecordingResponse> results = new ArrayList<>();
		for (String browserType : browserTypes) {
			results.add(executeRecordingForBrowser(actions, browserType));
		}
		return results;
	}

	private RecordingResponse executeRecordingForBrowser(List<Map<String, Object>> actions, String browserType) {
		LocalDateTime recordingStart = LocalDateTime.now();
		Browser targetBrowser = resolveBrowser(browserType);
		Map<String, Page> pages = new HashMap<>();
		List<RecordingStepResult> stepResults = new ArrayList<>();
		int passed = 0;
		int failed = 0;
		int totalAssertions = 0;
		int passedAssertions = 0;
		int failedAssertions = 0;
		int stepNum = 0;
		Page activePage = null;
		boolean usingSeparateBrowser = targetBrowser != this.browser;
		Map<String, String> storedVariables = new HashMap<>();
		String[] lastDialogMessage = new String[]{null};

		try {
			for (Map<String, Object> action : actions) {
				String name = (String) action.get("name");
				if (name == null) {
					// skip config entries (browserName, launchOptions, etc.)
					continue;
				}
				stepNum++;
				String pageAlias = (String) action.get("pageAlias");
				String url = (String) action.get("url");
				String selector = (String) action.get("selector");
				boolean isAssertion = name.startsWith("assert");
				String expected = null;
				String actual = null;
				String detail = null;

				LocalDateTime stepStart = LocalDateTime.now();
				try {
					switch (name) {
						case "openPage" -> {
							Page page = targetBrowser.newPage();
							if (pageAlias != null) {
								pages.put(pageAlias, page);
							}
							activePage = page;
							detail = "pageAlias=" + pageAlias;
							log.info("Step {}: openPage [{}]", stepNum, pageAlias);
						}
						case "navigate" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.navigate(url);
							activePage = page;
							detail = "url=" + url;
							log.info("Step {}: navigate to {}", stepNum, url);
						}
						case "click" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).click();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: click [{}]", stepNum, selector);
						}
						case "fill" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							page.locator(selector).fill(text);
							activePage = page;
							detail = "selector=" + selector + ", text=" + text;
							log.info("Step {}: fill [{}] with '{}'", stepNum, selector, text);
						}
						case "closePage" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.close();
							if (pageAlias != null) {
								pages.remove(pageAlias);
							}
							if (page == activePage) {
								activePage = pages.values().stream().findFirst().orElse(null);
							}
							detail = "pageAlias=" + pageAlias;
							log.info("Step {}: closePage [{}]", stepNum, pageAlias);
						}
						case "check" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).check();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: check [{}]", stepNum, selector);
						}
						case "uncheck" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).uncheck();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: uncheck [{}]", stepNum, selector);
						}
						case "select" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String value = (String) action.get("value");
							page.locator(selector).selectOption(value);
							activePage = page;
							detail = "selector=" + selector + ", value=" + value;
							log.info("Step {}: select [{}] value '{}'", stepNum, selector, value);
						}
						case "press" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String key = (String) action.get("key");
							page.locator(selector).press(key);
							activePage = page;
							detail = "selector=" + selector + ", key=" + key;
							log.info("Step {}: press [{}] key '{}'", stepNum, selector, key);
						}
						case "assertVisible" -> {
							Page page = getPage(pages, pageAlias, activePage);
							expected = "visible";
							boolean isVisible = page.locator(selector).isVisible();
							actual = isVisible ? "visible" : "hidden";
							if (!isVisible) {
								page.locator(selector).waitFor(new com.microsoft.playwright.Locator.WaitForOptions()
										.setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
								actual = "visible";
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertVisible [{}] - PASSED", stepNum, selector);
						}
						case "assertHidden" -> {
							Page page = getPage(pages, pageAlias, activePage);
							expected = "hidden";
							page.locator(selector).waitFor(new com.microsoft.playwright.Locator.WaitForOptions()
									.setState(com.microsoft.playwright.options.WaitForSelectorState.HIDDEN));
							actual = "hidden";
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertHidden [{}] - PASSED", stepNum, selector);
						}
						case "assertText" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							boolean substring = Boolean.TRUE.equals(action.get("substring"));
							actual = page.locator(selector).textContent();
							expected = substring ? "text containing '" + text + "'" : "'" + text + "'";
							if (substring) {
								if (actual == null || !actual.contains(text)) {
									throw new AssertionError("Expected text containing '" + text + "' but got '" + actual + "'");
								}
							} else {
								if (!text.equals(actual)) {
									throw new AssertionError("Expected text '" + text + "' but got '" + actual + "'");
								}
							}
							activePage = page;
							detail = "selector=" + selector + ", substring=" + substring;
							log.info("Step {}: assertText [{}] expected {} - PASSED", stepNum, selector, expected);
						}
						case "assertValue" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String value = (String) action.get("value");
							actual = page.locator(selector).inputValue();
							expected = "'" + value + "'";
							if (!value.equals(actual)) {
								throw new AssertionError("Expected value '" + value + "' but got '" + actual + "'");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertValue [{}] expected '{}' - PASSED", stepNum, selector, value);
						}
						case "assertChecked" -> {
							Page page = getPage(pages, pageAlias, activePage);
							boolean expectedChecked = !Boolean.FALSE.equals(action.get("checked"));
							expected = expectedChecked ? "checked" : "unchecked";
							boolean isChecked = page.locator(selector).isChecked();
							actual = isChecked ? "checked" : "unchecked";
							if (isChecked != expectedChecked) {
								throw new AssertionError("Expected " + expected + " but got " + actual);
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertChecked [{}] expected {} - PASSED", stepNum, selector, expected);
						}
						case "assertTitle" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							boolean substring = Boolean.TRUE.equals(action.get("substring"));
							actual = page.title();
							expected = substring ? "title containing '" + text + "'" : "'" + text + "'";
							if (substring) {
								if (actual == null || !actual.contains(text)) {
									throw new AssertionError("Expected title containing '" + text + "' but got '" + actual + "'");
								}
							} else {
								if (!text.equals(actual)) {
									throw new AssertionError("Expected title '" + text + "' but got '" + actual + "'");
								}
							}
							activePage = page;
							detail = "substring=" + substring;
							log.info("Step {}: assertTitle expected {} - PASSED", stepNum, expected);
						}
						case "assertURL" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String expectedUrl = (String) action.get("url");
							if (expectedUrl == null) {
								expectedUrl = (String) action.get("text");
							}
							boolean substring = Boolean.TRUE.equals(action.get("substring"));
							actual = page.url();
							expected = substring ? "URL containing '" + expectedUrl + "'" : "'" + expectedUrl + "'";
							if (substring) {
								if (actual == null || !actual.contains(expectedUrl)) {
									throw new AssertionError("Expected URL containing '" + expectedUrl + "' but got '" + actual + "'");
								}
							} else {
								if (!expectedUrl.equals(actual)) {
									throw new AssertionError("Expected URL '" + expectedUrl + "' but got '" + actual + "'");
								}
							}
							activePage = page;
							detail = "substring=" + substring;
							log.info("Step {}: assertURL expected {} - PASSED", stepNum, expected);
						}
						case "assertSnapshot" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String snapshot = (String) action.get("snapshot");
							actual = page.locator(selector).ariaSnapshot();
							expected = snapshot;
							if (snapshot != null && !snapshot.equals(actual)) {
								throw new AssertionError("Aria snapshot mismatch.\nExpected:\n" + snapshot + "\nActual:\n" + actual);
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertSnapshot [{}] - PASSED", stepNum, selector);
						}
						case "assertCount" -> {
							Page page = getPage(pages, pageAlias, activePage);
							int expectedCount = ((Number) action.get("count")).intValue();
							int actualCount = page.locator(selector).count();
							expected = String.valueOf(expectedCount);
							actual = String.valueOf(actualCount);
							if (actualCount != expectedCount) {
								throw new AssertionError("Expected count " + expectedCount + " but got " + actualCount);
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertCount [{}] expected {} - PASSED", stepNum, selector, expectedCount);
						}
						case "doubleClick" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).dblclick();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: doubleClick [{}]", stepNum, selector);
						}
						case "hover" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).hover();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: hover [{}]", stepNum, selector);
						}
						case "executeScript" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String script = (String) action.get("script");
							Object result = page.evaluate(script);
							activePage = page;
							detail = "script=" + (script != null && script.length() > 50 ? script.substring(0, 50) + "..." : script);
							log.info("Step {}: executeScript result={}", stepNum, result);
						}
						case "setViewportSize" -> {
							Page page = getPage(pages, pageAlias, activePage);
							int width = ((Number) action.get("width")).intValue();
							int height = ((Number) action.get("height")).intValue();
							page.setViewportSize(width, height);
							activePage = page;
							detail = "width=" + width + ", height=" + height;
							log.info("Step {}: setViewportSize {}x{}", stepNum, width, height);
						}
						case "pause" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String durationStr = (String) action.get("duration");
							long ms = 1000;
							if (durationStr != null && !durationStr.isEmpty()) {
								try { ms = Long.parseLong(durationStr); } catch (NumberFormatException ignored) {}
							}
							page.waitForTimeout(ms);
							detail = "duration=" + ms + "ms";
							log.info("Step {}: pause {}ms", stepNum, ms);
						}
						case "waitForPresent" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.ATTACHED));
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForPresent [{}]", stepNum, selector);
						}
						case "waitForVisible" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.VISIBLE));
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForVisible [{}]", stepNum, selector);
						}
						case "waitForEditable" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.VISIBLE));
							long deadline = System.currentTimeMillis() + 30000;
							while (!page.locator(selector).isEnabled() && System.currentTimeMillis() < deadline) {
								page.waitForTimeout(200);
							}
							if (!page.locator(selector).isEnabled()) {
								throw new TimeoutError("Element [" + selector + "] not editable within timeout");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForEditable [{}]", stepNum, selector);
						}
						case "waitForNotEditable" -> {
							Page page = getPage(pages, pageAlias, activePage);
							long deadline = System.currentTimeMillis() + 30000;
							while (page.locator(selector).isEnabled() && System.currentTimeMillis() < deadline) {
								page.waitForTimeout(200);
							}
							if (page.locator(selector).isEnabled()) {
								throw new TimeoutError("Element [" + selector + "] still editable after timeout");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForNotEditable [{}]", stepNum, selector);
						}
						case "waitForNotPresent" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.DETACHED));
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForNotPresent [{}]", stepNum, selector);
						}
						case "waitForNotVisible" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.HIDDEN));
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: waitForNotVisible [{}]", stepNum, selector);
						}
						case "waitForText" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String waitText = (String) action.get("text");
							page.locator(selector).waitFor(new Locator.WaitForOptions()
									.setState(WaitForSelectorState.VISIBLE));
							long deadline = System.currentTimeMillis() + 30000;
							while (System.currentTimeMillis() < deadline) {
								String content = page.locator(selector).textContent();
								if (content != null && content.contains(waitText)) break;
								page.waitForTimeout(200);
							}
							String finalContent = page.locator(selector).textContent();
							if (finalContent == null || !finalContent.contains(waitText)) {
								throw new TimeoutError("Text '" + waitText + "' not found in [" + selector + "] within timeout");
							}
							activePage = page;
							detail = "selector=" + selector + ", text=" + waitText;
							log.info("Step {}: waitForText [{}] '{}'", stepNum, selector, waitText);
						}
						case "dragAndDrop" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String sourceSelector = (String) action.get("sourceSelector");
							String targetSelector = (String) action.get("targetSelector");
							page.locator(sourceSelector).dragTo(page.locator(targetSelector));
							activePage = page;
							detail = "source=" + sourceSelector + ", target=" + targetSelector;
							log.info("Step {}: dragAndDrop [{}] -> [{}]", stepNum, sourceSelector, targetSelector);
						}
						case "editContent" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							page.locator(selector).evaluate("(el, val) => el.innerHTML = val", text);
							activePage = page;
							detail = "selector=" + selector + ", text=" + text;
							log.info("Step {}: editContent [{}]", stepNum, selector);
						}
						case "submit" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).evaluate("el => { const f = el.closest('form'); if (f) f.submit(); else el.submit(); }");
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: submit [{}]", stepNum, selector);
						}
						case "selectFrame" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String frameTarget = (String) action.get("frameTarget");
							if ("relative=top".equals(frameTarget) || "relative=parent".equals(frameTarget)) {
								// Return to main frame context - no action needed, page is the main frame
								detail = "frameTarget=" + frameTarget + " (back to main)";
							} else if (frameTarget != null && frameTarget.startsWith("index=")) {
								int frameIndex = Integer.parseInt(frameTarget.substring(6));
								List<Frame> frames = page.frames();
								if (frameIndex < frames.size()) {
									detail = "frameTarget=index " + frameIndex;
								} else {
									throw new PlaywrightException("Frame index " + frameIndex + " out of bounds (total: " + frames.size() + ")");
								}
							} else {
								// Try as frame name or id
								Frame frame = page.frame(frameTarget);
								if (frame == null) {
									throw new PlaywrightException("Frame '" + frameTarget + "' not found");
								}
								detail = "frameTarget=" + frameTarget;
							}
							activePage = page;
							log.info("Step {}: selectFrame [{}]", stepNum, frameTarget);
						}
						case "selectWindow" -> {
							String windowTarget = (String) action.get("windowTarget");
							if (windowTarget != null && windowTarget.startsWith("handle=")) {
								String handle = windowTarget.substring(7);
								if (storedVariables.containsKey(handle)) {
									handle = storedVariables.get(handle);
								}
								for (Page p : pages.values()) {
									if (handle.equals(String.valueOf(System.identityHashCode(p)))) {
										activePage = p;
										break;
									}
								}
							} else if ("win_ser_local".equals(windowTarget)) {
								activePage = pages.values().stream().findFirst().orElse(activePage);
							}
							detail = "windowTarget=" + windowTarget;
							log.info("Step {}: selectWindow [{}]", stepNum, windowTarget);
						}
						case "addSelection" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String selValue = (String) action.get("value");
							page.locator(selector).selectOption(new SelectOption().setLabel(selValue));
							activePage = page;
							detail = "selector=" + selector + ", value=" + selValue;
							log.info("Step {}: addSelection [{}] value '{}'", stepNum, selector, selValue);
						}
						case "removeSelection" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String selValue = (String) action.get("value");
							page.locator(selector).evaluate(
									"(el, val) => { for (const opt of el.options) { if (opt.text === val || opt.value === val) opt.selected = false; } }",
									selValue);
							activePage = page;
							detail = "selector=" + selector + ", value=" + selValue;
							log.info("Step {}: removeSelection [{}] value '{}'", stepNum, selector, selValue);
						}
						case "mouseDown" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).hover();
							page.mouse().down();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: mouseDown [{}]", stepNum, selector);
						}
						case "mouseUp" -> {
							Page page = getPage(pages, pageAlias, activePage);
							if (selector != null) {
								page.locator(selector).hover();
							}
							page.mouse().up();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: mouseUp [{}]", stepNum, selector);
						}
						case "mouseMove" -> {
							Page page = getPage(pages, pageAlias, activePage);
							page.locator(selector).hover();
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: mouseMove [{}]", stepNum, selector);
						}
						case "echo" -> {
							String echoText = (String) action.get("text");
							// Resolve stored variable references like ${varName}
							if (echoText != null) {
								for (Map.Entry<String, String> entry : storedVariables.entrySet()) {
									echoText = echoText.replace("${" + entry.getKey() + "}", entry.getValue());
								}
							}
							detail = "text=" + echoText;
							log.info("Step {}: echo '{}'", stepNum, echoText);
						}
						case "setDialogHandler" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String dialogAction = (String) action.get("dialogAction");
							String dialogText = (String) action.get("dialogText");
							page.onDialog(dialog -> {
								lastDialogMessage[0] = dialog.message();
								if ("dismiss".equals(dialogAction)) {
									dialog.dismiss();
								} else {
									dialog.accept(dialogText != null ? dialogText : "");
								}
							});
							activePage = page;
							detail = "dialogAction=" + dialogAction;
							log.info("Step {}: setDialogHandler action={}", stepNum, dialogAction);
						}
						case "store" -> {
							String storeText = (String) action.get("text");
							String varName = (String) action.get("varName");
							storedVariables.put(varName, storeText);
							detail = "varName=" + varName + ", value=" + storeText;
							log.info("Step {}: store '{}' = '{}'", stepNum, varName, storeText);
						}
						case "storeText" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String storedText = page.locator(selector).textContent();
							storedVariables.put(varName, storedText);
							activePage = page;
							detail = "selector=" + selector + ", varName=" + varName;
							log.info("Step {}: storeText [{}] -> '{}' = '{}'", stepNum, selector, varName, storedText);
						}
						case "storeTitle" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String title = page.title();
							storedVariables.put(varName, title);
							activePage = page;
							detail = "varName=" + varName;
							log.info("Step {}: storeTitle '{}' = '{}'", stepNum, varName, title);
						}
						case "storeValue" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String val = page.locator(selector).inputValue();
							storedVariables.put(varName, val);
							activePage = page;
							detail = "selector=" + selector + ", varName=" + varName;
							log.info("Step {}: storeValue [{}] -> '{}' = '{}'", stepNum, selector, varName, val);
						}
						case "storeAttribute" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String attrTarget = (String) action.get("attributeTarget");
							String attrSelector = attrTarget;
							String attrName = "value";
							if (attrTarget != null && attrTarget.contains("@")) {
								int idx = attrTarget.lastIndexOf('@');
								attrSelector = convertSelector(attrTarget.substring(0, idx), null);
								attrName = attrTarget.substring(idx + 1);
							}
							String attrValue = page.locator(attrSelector).getAttribute(attrName);
							storedVariables.put(varName, attrValue);
							activePage = page;
							detail = "target=" + attrTarget + ", varName=" + varName;
							log.info("Step {}: storeAttribute [{}] -> '{}' = '{}'", stepNum, attrTarget, varName, attrValue);
						}
						case "storeXpathCount" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String xpath = (String) action.get("xpath");
							String xpathSelector = xpath;
							if (xpath != null && !xpath.startsWith("xpath=")) {
								xpathSelector = "xpath=" + xpath;
							}
							int count = page.locator(xpathSelector).count();
							storedVariables.put(varName, String.valueOf(count));
							activePage = page;
							detail = "xpath=" + xpath + ", varName=" + varName;
							log.info("Step {}: storeXpathCount [{}] -> '{}' = {}", stepNum, xpath, varName, count);
						}
						case "storeWindowHandle" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String varName = (String) action.get("varName");
							String handle = String.valueOf(System.identityHashCode(page));
							storedVariables.put(varName, handle);
							activePage = page;
							detail = "varName=" + varName;
							log.info("Step {}: storeWindowHandle '{}' = '{}'", stepNum, varName, handle);
						}
						case "storeJson" -> {
							String json = (String) action.get("json");
							String varName = (String) action.get("varName");
							storedVariables.put(varName, json);
							detail = "varName=" + varName;
							log.info("Step {}: storeJson '{}' = '{}'", stepNum, varName, json);
						}
						case "assertEditable" -> {
							Page page = getPage(pages, pageAlias, activePage);
							expected = "editable";
							boolean enabled = page.locator(selector).isEnabled();
							boolean readonly = "true".equals(page.locator(selector).getAttribute("readonly"));
							actual = (enabled && !readonly) ? "editable" : "not editable";
							if (!enabled || readonly) {
								throw new AssertionError("Expected element to be editable but it is " + actual);
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertEditable [{}] - PASSED", stepNum, selector);
						}
						case "assertNotEditable" -> {
							Page page = getPage(pages, pageAlias, activePage);
							expected = "not editable";
							boolean enabled = page.locator(selector).isEnabled();
							boolean readonly = "true".equals(page.locator(selector).getAttribute("readonly"));
							actual = (enabled && !readonly) ? "editable" : "not editable";
							if (enabled && !readonly) {
								throw new AssertionError("Expected element to be not editable but it is editable");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertNotEditable [{}] - PASSED", stepNum, selector);
						}
						case "assertNotText" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							actual = page.locator(selector).textContent();
							expected = "text NOT equal to '" + text + "'";
							if (text.equals(actual)) {
								throw new AssertionError("Expected text NOT to be '" + text + "' but it was");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertNotText [{}] expected {} - PASSED", stepNum, selector, expected);
						}
						case "assertSelectedLabel" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							expected = "'" + text + "'";
							actual = (String) page.locator(selector).evaluate(
									"el => el.options[el.selectedIndex] ? el.options[el.selectedIndex].text : ''");
							if (!text.equals(actual)) {
								throw new AssertionError("Expected selected label '" + text + "' but got '" + actual + "'");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertSelectedLabel [{}] expected '{}' - PASSED", stepNum, selector, text);
						}
						case "assertNotSelectedLabel" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String text = (String) action.get("text");
							expected = "label NOT '" + text + "'";
							actual = (String) page.locator(selector).evaluate(
									"el => el.options[el.selectedIndex] ? el.options[el.selectedIndex].text : ''");
							if (text.equals(actual)) {
								throw new AssertionError("Expected selected label NOT to be '" + text + "' but it was");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertNotSelectedLabel [{}] expected {} - PASSED", stepNum, selector, expected);
						}
						case "assertSelectedValue" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String assertValue = (String) action.get("value");
							expected = "'" + assertValue + "'";
							actual = page.locator(selector).inputValue();
							if (!assertValue.equals(actual)) {
								throw new AssertionError("Expected selected value '" + assertValue + "' but got '" + actual + "'");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertSelectedValue [{}] expected '{}' - PASSED", stepNum, selector, assertValue);
						}
						case "assertNotSelectedValue" -> {
							Page page = getPage(pages, pageAlias, activePage);
							String assertValue = (String) action.get("value");
							expected = "value NOT '" + assertValue + "'";
							actual = page.locator(selector).inputValue();
							if (assertValue.equals(actual)) {
								throw new AssertionError("Expected selected value NOT to be '" + assertValue + "' but it was");
							}
							activePage = page;
							detail = "selector=" + selector;
							log.info("Step {}: assertNotSelectedValue [{}] expected {} - PASSED", stepNum, selector, expected);
						}
						case "assertAlert" -> {
							String text = (String) action.get("text");
							expected = "'" + text + "'";
							actual = lastDialogMessage[0];
							if (actual == null) {
								throw new AssertionError("Expected alert with text '" + text + "' but no dialog was captured");
							}
							if (!text.equals(actual)) {
								throw new AssertionError("Expected alert text '" + text + "' but got '" + actual + "'");
							}
							detail = "expectedText=" + text;
							log.info("Step {}: assertAlert expected '{}' - PASSED", stepNum, text);
						}
						case "assertVariable" -> {
							String varName = (String) action.get("varName");
							String expectedValue = (String) action.get("expectedValue");
							expected = "'" + expectedValue + "'";
							actual = storedVariables.get(varName);
							if (!expectedValue.equals(actual)) {
								throw new AssertionError("Expected variable '" + varName + "' to be '" + expectedValue + "' but got '" + actual + "'");
							}
							detail = "varName=" + varName;
							log.info("Step {}: assertVariable '{}' expected '{}' - PASSED", stepNum, varName, expectedValue);
						}
						default -> {
							detail = "unknown action";
							log.warn("Step {}: unknown action '{}'", stepNum, name);
						}
					}

					if (isAssertion) {
						totalAssertions++;
						passedAssertions++;
					}

					LocalDateTime stepEnd = LocalDateTime.now();
					String pageTitle = safeTitle(activePage);
					String pageUrl = safeUrl(activePage);

					stepResults.add(RecordingStepResult.builder()
							.step(stepNum)
							.action(name)
							.status("SUCCESS")
							.browserType(browserType)
							.selector(selector)
							.detail(detail)
							.pageTitle(pageTitle)
							.pageUrl(pageUrl)
							.expected(expected)
							.actual(actual)
							.startDateTime(stepStart)
							.endDateTime(stepEnd)
							.totalTimeTaken(formatDuration(Duration.between(stepStart, stepEnd)))
							.build());
					passed++;
				} catch (TimeoutError e) {
					log.error("Step {} TIMEOUT: action='{}', selector='{}', detail='{}' - {}",
							stepNum, name, selector, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "TIMEOUT: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (PlaywrightException e) {
					log.error("Step {} PLAYWRIGHT_ERROR: action='{}', selector='{}', detail='{}' - {}",
							stepNum, name, selector, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "PLAYWRIGHT_ERROR: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (AssertionError e) {
					log.error("Step {} ASSERTION_FAILED: action='{}', selector='{}', expected='{}', actual='{}' - {}",
							stepNum, name, selector, expected, actual, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "ASSERTION_FAILED: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (ClassCastException e) {
					log.error("Step {} INVALID_DATA: action='{}', detail='{}' - Bad data type in action parameters: {}",
							stepNum, name, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "INVALID_DATA: Bad data type - " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (NullPointerException e) {
					log.error("Step {} NULL_REFERENCE: action='{}', selector='{}', detail='{}' - Missing required field: {}",
							stepNum, name, selector, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "NULL_REFERENCE: Missing required field - " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (IllegalArgumentException e) {
					log.error("Step {} INVALID_ARGUMENT: action='{}', selector='{}', detail='{}' - {}",
							stepNum, name, selector, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "INVALID_ARGUMENT: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (IllegalStateException e) {
					log.error("Step {} ILLEGAL_STATE: action='{}', selector='{}', detail='{}' - {}",
							stepNum, name, selector, detail, e.getMessage());

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name, "ILLEGAL_STATE: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				} catch (Exception e) {
					log.error("Step {} UNEXPECTED_ERROR: action='{}', selector='{}', detail='{}' - [{}] {}",
							stepNum, name, selector, detail, e.getClass().getSimpleName(), e.getMessage(), e);

					if (isAssertion) { totalAssertions++; failedAssertions++; }
					stepResults.add(buildFailedStep(stepNum, name,
							"UNEXPECTED_ERROR [" + e.getClass().getSimpleName() + "]: " + e.getMessage(),
							selector, detail, activePage, expected, actual, stepStart, browserType));
					failed++;
				}
			}

			String finalTitle = safeTitle(activePage);
			String finalUrl = safeUrl(activePage);
			LocalDateTime recordingEnd = LocalDateTime.now();

			return RecordingResponse.builder()
					.status(failed == 0 ? "SUCCESS" : "PARTIAL")
					.browserType(browserType)
					.totalSteps(stepNum)
					.passedSteps(passed)
					.failedSteps(failed)
					.totalAssertions(totalAssertions)
					.passedAssertions(passedAssertions)
					.failedAssertions(failedAssertions)
					.finalPageTitle(finalTitle)
					.finalPageUrl(finalUrl)
					.steps(stepResults)
					.startDateTime(recordingStart)
					.endDateTime(recordingEnd)
					.totalTimeTaken(formatDuration(Duration.between(recordingStart, recordingEnd)))
					.build();
		} catch (PlaywrightException e) {
			log.error("Recording execution failed with PLAYWRIGHT_ERROR: {}", e.getMessage(), e);
			LocalDateTime recordingEnd = LocalDateTime.now();
			return RecordingResponse.builder()
					.status("ERROR")
					.message("PLAYWRIGHT_ERROR: " + e.getMessage())
					.browserType(browserType)
					.totalSteps(stepNum)
					.passedSteps(passed)
					.failedSteps(failed)
					.totalAssertions(totalAssertions)
					.passedAssertions(passedAssertions)
					.failedAssertions(failedAssertions)
					.steps(stepResults)
					.startDateTime(recordingStart)
					.endDateTime(recordingEnd)
					.totalTimeTaken(formatDuration(Duration.between(recordingStart, recordingEnd)))
					.build();
		} catch (IllegalStateException e) {
			log.error("Recording execution failed with ILLEGAL_STATE: {}", e.getMessage(), e);
			LocalDateTime recordingEnd = LocalDateTime.now();
			return RecordingResponse.builder()
					.status("ERROR")
					.message("ILLEGAL_STATE: " + e.getMessage())
					.browserType(browserType)
					.totalSteps(stepNum)
					.passedSteps(passed)
					.failedSteps(failed)
					.totalAssertions(totalAssertions)
					.passedAssertions(passedAssertions)
					.failedAssertions(failedAssertions)
					.steps(stepResults)
					.startDateTime(recordingStart)
					.endDateTime(recordingEnd)
					.totalTimeTaken(formatDuration(Duration.between(recordingStart, recordingEnd)))
					.build();
		} catch (Exception e) {
			log.error("Recording execution failed with UNEXPECTED_ERROR [{}]: {}",
					e.getClass().getSimpleName(), e.getMessage(), e);
			LocalDateTime recordingEnd = LocalDateTime.now();
			return RecordingResponse.builder()
					.status("ERROR")
					.message("UNEXPECTED_ERROR [" + e.getClass().getSimpleName() + "]: " + e.getMessage())
					.browserType(browserType)
					.totalSteps(stepNum)
					.passedSteps(passed)
					.failedSteps(failed)
					.totalAssertions(totalAssertions)
					.passedAssertions(passedAssertions)
					.failedAssertions(failedAssertions)
					.steps(stepResults)
					.startDateTime(recordingStart)
					.endDateTime(recordingEnd)
					.totalTimeTaken(formatDuration(Duration.between(recordingStart, recordingEnd)))
					.build();
		} finally {
			for (Page page : pages.values()) {
				try { page.close(); } catch (Exception ignored) {}
			}
			if (usingSeparateBrowser) {
				try { targetBrowser.close(); } catch (Exception ignored) {}
			}
		}
	}

	private RegionConfig resolveRegion(String region) {
		if (region == null || region.isBlank()) {
			return RegionConfig.of("US", "en-US", "America/New_York", 40.7128, -74.0060);
		}
		return switch (region.toUpperCase()) {
			case "US" -> RegionConfig.of("US", "en-US", "America/New_York", 40.7128, -74.0060);
			case "US-WEST" -> RegionConfig.of("US-WEST", "en-US", "America/Los_Angeles", 34.0522, -118.2437);
			case "US-CENTRAL" -> RegionConfig.of("US-CENTRAL", "en-US", "America/Chicago", 41.8781, -87.6298);
			case "EU", "DE" -> RegionConfig.of("EU/DE", "de-DE", "Europe/Berlin", 52.5200, 13.4050);
			case "UK", "GB" -> RegionConfig.of("UK", "en-GB", "Europe/London", 51.5074, -0.1278);
			case "FR" -> RegionConfig.of("FR", "fr-FR", "Europe/Paris", 48.8566, 2.3522);
			case "IN" -> RegionConfig.of("IN", "en-IN", "Asia/Kolkata", 28.6139, 77.2090);
			case "JP" -> RegionConfig.of("JP", "ja-JP", "Asia/Tokyo", 35.6762, 139.6503);
			case "CN" -> RegionConfig.of("CN", "zh-CN", "Asia/Shanghai", 31.2304, 121.4737);
			case "AU" -> RegionConfig.of("AU", "en-AU", "Australia/Sydney", -33.8688, 151.2093);
			case "BR" -> RegionConfig.of("BR", "pt-BR", "America/Sao_Paulo", -23.5505, -46.6333);
			case "KR" -> RegionConfig.of("KR", "ko-KR", "Asia/Seoul", 37.5665, 126.9780);
			case "SG" -> RegionConfig.of("SG", "en-SG", "Asia/Singapore", 1.3521, 103.8198);
			case "AE" -> RegionConfig.of("AE", "ar-AE", "Asia/Dubai", 25.2048, 55.2708);
			case "CA" -> RegionConfig.of("CA", "en-CA", "America/Toronto", 43.6532, -79.3832);
			default -> {
				log.warn("Unknown region '{}', falling back to US", region);
				yield RegionConfig.of("US", "en-US", "America/New_York", 40.7128, -74.0060);
			}
		};
	}

	private static class RegionConfig {
		final String name;
		final String locale;
		final String timezoneId;
		final Geolocation geolocation;

		private RegionConfig(String name, String locale, String timezoneId, Geolocation geolocation) {
			this.name = name;
			this.locale = locale;
			this.timezoneId = timezoneId;
			this.geolocation = geolocation;
		}

		static RegionConfig of(String name, String locale, String timezoneId, double lat, double lon) {
			return new RegionConfig(name, locale, timezoneId, new Geolocation(lat, lon));
		}
	}

	private Browser resolveBrowser(String browserType) {
		if (browserType == null || browserType.isBlank() || "chromium".equalsIgnoreCase(browserType)) {
			return this.browser;
		}
		BrowserType.LaunchOptions opts = new BrowserType.LaunchOptions().setHeadless(true);
		return switch (browserType.toLowerCase()) {
			case "firefox" -> {
				log.info("Launching Firefox browser for recording");
				yield playwright.firefox().launch(opts);
			}
			case "webkit" -> {
				log.info("Launching WebKit browser for recording");
				yield playwright.webkit().launch(opts);
			}
			case "edge", "msedge" -> {
				log.info("Launching Edge browser for recording");
				yield playwright.chromium().launch(opts.setChannel("msedge"));
			}
			default -> {
				log.warn("Unknown browser type '{}', falling back to Chromium", browserType);
				yield this.browser;
			}
		};
	}

	private RecordingStepResult buildFailedStep(int stepNum, String action, String message,
			String selector, String detail, Page activePage, String expected, String actual,
			LocalDateTime stepStart, String browserType) {
		LocalDateTime stepEnd = LocalDateTime.now();
		return RecordingStepResult.builder()
				.step(stepNum)
				.action(action)
				.status("FAILED")
				.browserType(browserType)
				.message(message)
				.selector(selector)
				.detail(detail)
				.pageTitle(safeTitle(activePage))
				.pageUrl(safeUrl(activePage))
				.expected(expected)
				.actual(actual)
				.startDateTime(stepStart)
				.endDateTime(stepEnd)
				.totalTimeTaken(formatDuration(Duration.between(stepStart, stepEnd)))
				.build();
	}

	private String safeTitle(Page page) {
		try { return page != null ? page.title() : null; } catch (Exception e) { return null; }
	}

	private String safeUrl(Page page) {
		try { return page != null ? page.url() : null; } catch (Exception e) { return null; }
	}

	private Page getPage(Map<String, Page> pages, String pageAlias, Page activePage) {
		if (pageAlias != null && pages.containsKey(pageAlias)) {
			return pages.get(pageAlias);
		}
		return activePage;
	}

	private String formatDuration(Duration duration) {
		long totalMs = duration.toMillis();
		if (totalMs < 1000) {
			return totalMs + "ms";
		}
		long seconds = totalMs / 1000;
		long ms = totalMs % 1000;
		if (seconds < 60) {
			return seconds + "s " + ms + "ms";
		}
		long minutes = seconds / 60;
		seconds = seconds % 60;
		return minutes + "m " + seconds + "s " + ms + "ms";
	}

	private String convertSelector(String target, List<List<String>> targets) {
		if (target == null) return null;

		// Try CSS selectors from targets list first (most reliable for Playwright)
		if (targets != null) {
			for (List<String> t : targets) {
				if (t.size() >= 2 && "css:finder".equals(t.get(1))) {
					return t.get(0).startsWith("css=") ? t.get(0).substring(4) : t.get(0);
				}
			}
		}

		// Convert Selenium IDE locator strategies to Playwright selectors
		if (target.startsWith("id=")) {
			return "#" + target.substring(3);
		} else if (target.startsWith("name=")) {
			return "[name=\"" + target.substring(5) + "\"]";
		} else if (target.startsWith("css=")) {
			return target.substring(4);
		} else if (target.startsWith("xpath=")) {
			return "xpath=" + target.substring(6);
		} else if (target.startsWith("linkText=")) {
			return "text=" + target.substring(9);
		} else if (target.startsWith("partialLinkText=")) {
			return "text=" + target.substring(16);
		} else if (target.startsWith("//")) {
			return "xpath=" + target;
		} else {
			return target;
		}
	}

	private PlaywrightResponse executeOnBrowser(Map<String, Object> request) {
		LocalDateTime start = LocalDateTime.now();
		Page page = null;
		try {
			String url = (String) request.get("url");
			if (url == null || url.isBlank()) {
				LocalDateTime end = LocalDateTime.now();
				return PlaywrightResponse.builder()
						.status("ERROR")
						.message("'url' is required")
						.browserType("chromium")
						.startDateTime(start)
						.endDateTime(end)
						.totalTimeTaken(formatDuration(Duration.between(start, end)))
						.build();
			}

			String script = (String) request.get("script");
			boolean takeScreenshot = Boolean.TRUE.equals(request.get("takeScreenshot"));
			boolean captureContent = Boolean.TRUE.equals(request.get("captureContent"));

			page = browser.newPage();
			page.navigate(url);

			String pageTitle = page.title();
			String pageUrl = page.url();

			Object scriptResult = null;
			if (script != null && !script.isBlank()) {
				scriptResult = page.evaluate(script);
			}

			String screenshot = null;
			if (takeScreenshot) {
				byte[] screenshotBytes = page.screenshot();
				screenshot = Base64.getEncoder().encodeToString(screenshotBytes);
			}

			String pageContent = null;
			if (captureContent) {
				pageContent = page.content();
			}

			LocalDateTime end = LocalDateTime.now();
			return PlaywrightResponse.builder()
					.status("SUCCESS")
					.browserType("chromium")
					.pageTitle(pageTitle)
					.pageUrl(pageUrl)
					.scriptResult(scriptResult)
					.screenshot(screenshot)
					.pageContent(pageContent)
					.startDateTime(start)
					.endDateTime(end)
					.totalTimeTaken(formatDuration(Duration.between(start, end)))
					.build();
		} catch (Exception e) {
			log.error("Playwright execution failed", e);
			LocalDateTime end = LocalDateTime.now();
			return PlaywrightResponse.builder()
					.status("ERROR")
					.message(e.getMessage())
					.browserType("chromium")
					.startDateTime(start)
					.endDateTime(end)
					.totalTimeTaken(formatDuration(Duration.between(start, end)))
					.build();
		} finally {
			if (page != null) {
				page.close();
			}
		}
	}
}
