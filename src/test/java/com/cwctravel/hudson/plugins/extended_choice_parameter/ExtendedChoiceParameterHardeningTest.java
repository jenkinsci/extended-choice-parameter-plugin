package com.cwctravel.hudson.plugins.extended_choice_parameter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import hudson.security.ACL;
import hudson.security.ACLContext;
import hudson.security.FullControlOnceLoggedInAuthorizationStrategy;
import java.io.File;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
public class ExtendedChoiceParameterHardeningTest {
  private JenkinsRule r;

  @BeforeEach
  public void setUp(JenkinsRule r) {
    this.r = r;
  }

  @Test
  public void sanitizesGeneratedFileNames() throws Exception {
    assertEquals("normal.name-1", ExtendedChoiceParameterDefinition.toSafeFileName(
        "normal.name-1"));
    String traversal = ExtendedChoiceParameterDefinition.toSafeFileName("../escape");
    assertFalse(traversal.contains(".."));
    assertTrue(traversal.startsWith("ecp-"));
    assertNotEquals(traversal,
        ExtendedChoiceParameterDefinition.toSafeFileName("..\\escape"));

    String parameterName = "../escape";
    ExtendedChoiceParameterDefinition definition = new ExtendedChoiceParameterDefinition(
        parameterName, ExtendedChoiceParameterDefinition.PARAMETER_TYPE_JSON, null, null,
        null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, true, false, 5, null, ",");
    FreeStyleProject project = r.createFreeStyleProject();
    project.addProperty(new ParametersDefinitionProperty(definition));
    ExtendedChoiceParameterValue value =
        new ExtendedChoiceParameterValue(parameterName, "{\"key\":\"value\"}");
    FreeStyleBuild build = project.scheduleBuild2(0, new ParametersAction(value)).get();
    r.assertBuildStatusSuccess(build);
    value.createVariableResolver(build).resolve(parameterName);

    File parametersDir = new File(build.getRootDir(), "parameters");
    File[] files = parametersDir.listFiles();
    assertTrue(files != null && files.length == 1, parametersDir.getAbsolutePath());
    assertTrue(files[0].getName().startsWith("ecp-"));
    assertTrue(files[0].getName().endsWith(".json"));
    assertFalse(new File(build.getRootDir().getParentFile(), "escape.json").exists());
  }

  @Test
  public void unapprovedGroovyScriptIsNotExecuted() throws Exception {
    r.jenkins.setSecurityRealm(r.createDummySecurityRealm());
    FullControlOnceLoggedInAuthorizationStrategy strategy =
        new FullControlOnceLoggedInAuthorizationStrategy();
    strategy.setAllowAnonymousRead(true);
    r.jenkins.setAuthorizationStrategy(strategy);

    String script = "return ['value1','value2']";
    ExtendedChoiceParameterDefinition definition = new ExtendedChoiceParameterDefinition(
        "param", ExtendedChoiceParameterDefinition.PARAMETER_TYPE_SINGLE_SELECT, null, null,
        null, script, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, false, false, 5, null, ",");

    try (ACLContext ignored = ACL.as2(Jenkins.ANONYMOUS2)) {
      assertTrue(definition.hasUnapprovedScripts());
      assertNull(definition.getParameterDefinitionInfo().getEffectiveValue());
    }
  }
}
