package com.cwctravel.hudson.plugins.extended_choice_parameter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.security.FullControlOnceLoggedInAuthorizationStrategy;
import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.htmlunit.HttpMethod;
import org.htmlunit.Page;
import org.htmlunit.WebRequest;
import org.htmlunit.util.NameValuePair;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
public class ExtendedChoiceParameterDefinitionTest {
  private static final String DESCRIPTOR_URL = "job/p/descriptorByName/"
      + "com.cwctravel.hudson.plugins.extended_choice_parameter."
      + "ExtendedChoiceParameterDefinition/";

  private JenkinsRule r;

  private File allowedDir;

  @BeforeEach
  public void setUp(JenkinsRule r) throws Exception {
    this.r = r;
    allowedDir = new File(r.jenkins.getRootDir(), "allowed-files");
    Files.createDirectories(allowedDir.toPath());
    ExtendedChoiceParameterConfiguration.get().setAllowedFileBaseDir(allowedDir.getAbsolutePath());
  }

  private File createPropertyFile() throws Exception {
    File propertyFile = new File(allowedDir, "choices.properties");
    Files.write(propertyFile.toPath(), "key=value1,value2\n".getBytes(StandardCharsets.UTF_8));
    return propertyFile;
  }

  private WebRequest createValidationRequest(String method, boolean defaultValue,
      String propertyFile, String propertyKey) throws Exception {
    WebRequest request = new WebRequest(new URL(r.getURL(), DESCRIPTOR_URL + method),
        HttpMethod.POST);
    String fileParam = defaultValue ? "defaultPropertyFile" : "propertyFile";
    String keyParam = defaultValue ? "defaultPropertyKey" : "propertyKey";
    request.setRequestParameters(java.util.List.of(
        new NameValuePair(fileParam, propertyFile),
        new NameValuePair(keyParam, propertyKey),
        new NameValuePair("type", ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT)));
    return request;
  }

  @Test
  public void formValidationRequiresPost() throws Exception {
    r.createFreeStyleProject("p");
    File propertyFile = createPropertyFile();
    JenkinsRule.WebClient wc = r.createWebClient()
        .withThrowExceptionOnFailingStatusCode(false);

    WebRequest request = createValidationRequest("checkPropertyFile", false,
        propertyFile.getAbsolutePath(), "key");
    request.setHttpMethod(HttpMethod.GET);
    Page page = wc.getPage(request);

    assertTrue(page.getWebResponse().getStatusCode() >= 400,
        "GET must not be accepted for form validation");
  }

  @Test
  public void formValidationRequiresItemConfigurePermission() throws Exception {
    r.createFreeStyleProject("p");
    r.jenkins.setSecurityRealm(r.createDummySecurityRealm());
    FullControlOnceLoggedInAuthorizationStrategy strategy =
        new FullControlOnceLoggedInAuthorizationStrategy();
    strategy.setAllowAnonymousRead(true);
    r.jenkins.setAuthorizationStrategy(strategy);

    File propertyFile = createPropertyFile();

    JenkinsRule.WebClient anonymous = r.createWebClient().withJavaScriptEnabled(false);
    for (String method : new String[] {"checkPropertyFile", "checkPropertyKey"}) {
      WebRequest request = anonymous.addCrumb(
          createValidationRequest(method, false, propertyFile.getAbsolutePath(), "missing"));
      Page page = anonymous.getPage(request);
      String content = page.getWebResponse().getContentAsString();
      assertEquals(200, page.getWebResponse().getStatusCode());
      assertTrue(content.contains("<div/>"),
          "anonymous user must not be able to validate property files: " + content);
      assertFalse(content.contains("doesn't exist"));
    }
    for (String method : new String[] {"checkDefaultPropertyFile", "checkDefaultPropertyKey"}) {
      WebRequest request = anonymous.addCrumb(
          createValidationRequest(method, true, propertyFile.getAbsolutePath(), "missing"));
      Page page = anonymous.getPage(request);
      String content = page.getWebResponse().getContentAsString();
      assertEquals(200, page.getWebResponse().getStatusCode());
      assertTrue(content.contains("<div/>"),
          "anonymous user must not be able to validate default property files: " + content);
      assertFalse(content.contains("doesn't exist"));
    }

    JenkinsRule.WebClient authorized = r.createWebClient().withJavaScriptEnabled(false)
        .login("alice");
    WebRequest request = authorized.addCrumb(
        createValidationRequest("checkPropertyFile", false, propertyFile.getAbsolutePath(), "missing"));
    Page page = authorized.getPage(request);
    String content = page.getWebResponse().getContentAsString();
    assertFalse(content.contains("<div/>"),
        "authorized user should get a validation warning for a missing key");
    assertTrue(content.contains("exist in this property file"), content);
  }
}
