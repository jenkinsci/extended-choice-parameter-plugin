package com.cwctravel.hudson.plugins.extended_choice_parameter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.util.FormValidation;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
public class ExtendedChoiceParameterFileAccessTest {
  private JenkinsRule r;

  private File allowedDir;
  private File allowedPropertyFile;
  private File outsidePropertyFile;

  @BeforeEach
  public void setUp(JenkinsRule r) throws Exception {
    this.r = r;
    allowedDir = new File(r.jenkins.getRootDir(), "allowed-files");
    Files.createDirectories(allowedDir.toPath());
    allowedPropertyFile = new File(allowedDir, "choices.properties");
    Files.write(allowedPropertyFile.toPath(),
        "key=value1,value2\n".getBytes(StandardCharsets.UTF_8));
    outsidePropertyFile = new File(r.jenkins.getRootDir(), "secret.properties");
    Files.write(outsidePropertyFile.toPath(),
        "key=secret1,secret2\n".getBytes(StandardCharsets.UTF_8));
    ExtendedChoiceParameterConfiguration.get().setAllowedFileBaseDir(allowedDir.getAbsolutePath());
  }

  private static ExtendedChoiceParameterDefinition createDefinition(String type, String value,
      String propertyFile, String propertyKey, String javascriptFile) {
    return new ExtendedChoiceParameterDefinition("param", type, value, null,
        propertyFile, null, null, null, null, propertyKey,
        null, null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        javascriptFile, null, false, false, 5, null, ",");
  }

  @Test
  public void allowsFilesInsideConfiguredBaseDirectory() throws Exception {
    ExtendedChoiceParameterDefinition definition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, "",
        allowedPropertyFile.getAbsolutePath(), "key", null);
    assertEquals("value1,value2",
        definition.getParameterDefinitionInfo().getEffectiveValue());

    File allowedScript = new File(allowedDir, "editor.js");
    Files.write(allowedScript.toPath(), "var value = 1;".getBytes(StandardCharsets.UTF_8));
    ExtendedChoiceParameterDefinition jsonDefinition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_JSON, "", null, null,
        allowedScript.getAbsolutePath());
    assertEquals("var value = 1;", jsonDefinition.getJSONEditorScript());
  }

  @Test
  public void deniesFilesOutsideConfiguredBaseDirectory() throws Exception {
    ExtendedChoiceParameterDefinition definition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, "",
        outsidePropertyFile.getAbsolutePath(), "key", null);
    assertNull(definition.getParameterDefinitionInfo().getEffectiveValue());

    ExtendedChoiceParameterDefinition traversalDefinition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, "",
        new File(allowedDir, "../secret.properties").getAbsolutePath(), "key", null);
    assertNull(traversalDefinition.getParameterDefinitionInfo().getEffectiveValue());

    ExtendedChoiceParameterDefinition jsonDefinition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_JSON, "", null, null,
        outsidePropertyFile.getAbsolutePath());
    assertNull(jsonDefinition.getJSONEditorScript());

    FreeStyleProject project = r.createFreeStyleProject("p");
    ExtendedChoiceParameterDefinition.DescriptorImpl descriptor =
        r.jenkins.getDescriptorByType(ExtendedChoiceParameterDefinition.DescriptorImpl.class);
    FormValidation validation = descriptor.doCheckPropertyFile(
        outsidePropertyFile.getAbsolutePath(), "key",
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, project);
    String rendered = validation.renderHtml();
    assertTrue(rendered.contains("outside"), rendered);
    assertFalse(rendered.contains("secret1"), rendered);
  }

  @Test
  public void deniesSymlinkEscapingConfiguredBaseDirectory() throws Exception {
    Path link = new File(allowedDir, "escape.properties").toPath();
    Files.createSymbolicLink(link, outsidePropertyFile.toPath());

    ExtendedChoiceParameterDefinition definition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, "",
        link.toString(), "key", null);
    assertNull(definition.getParameterDefinitionInfo().getEffectiveValue());
  }

  @Test
  public void disablesFileAccessWithoutConfiguredBaseDirectory() throws Exception {
    ExtendedChoiceParameterConfiguration.get().setAllowedFileBaseDir(null);

    ExtendedChoiceParameterDefinition definition = createDefinition(
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, "",
        allowedPropertyFile.getAbsolutePath(), "key", null);
    assertNull(definition.getParameterDefinitionInfo().getEffectiveValue());

    FreeStyleProject project = r.createFreeStyleProject("p");
    ExtendedChoiceParameterDefinition.DescriptorImpl descriptor =
        r.jenkins.getDescriptorByType(ExtendedChoiceParameterDefinition.DescriptorImpl.class);
    FormValidation validation = descriptor.doCheckPropertyFile(
        allowedPropertyFile.getAbsolutePath(), "key",
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, project);
    String rendered = validation.renderHtml();
    assertTrue(rendered.contains("disabled"), rendered);
  }
}
