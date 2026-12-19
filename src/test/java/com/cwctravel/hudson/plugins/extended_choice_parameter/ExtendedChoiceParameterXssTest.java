package com.cwctravel.hudson.plugins.extended_choice_parameter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.markup.MarkupFormatter;
import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import java.io.IOException;
import org.jenkinsci.plugins.scriptsecurity.scripts.ScriptApproval;
import org.jenkinsci.plugins.scriptsecurity.scripts.languages.GroovyLanguage;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
public class ExtendedChoiceParameterXssTest {
  private JenkinsRule r;

  @BeforeEach
  public void setUp(JenkinsRule r) {
    this.r = r;
  }

  private static ExtendedChoiceParameterDefinition createDefinition(String name, String type,
      String value, String descriptionPropertyValue) {
    return createDefinition(name, type, value, descriptionPropertyValue, null, null);
  }

  private static ExtendedChoiceParameterDefinition createDefinition(String name, String type,
      String value, String descriptionPropertyValue, String description, String defaultValue) {
    return new ExtendedChoiceParameterDefinition(name, type, value, null,
        null, null, null, null, null, null,
        defaultValue, null, null, null, null, null, null,
        descriptionPropertyValue, null, null, null, null, null, null,
        null, null, false, false, 5, description, ",");
  }

  private static class TestMarkupFormatter extends MarkupFormatter {
    @Override
    public void translate(String markup, @NonNull Writer output) throws IOException {
      java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[<>]").matcher(markup);
      StringBuffer buf = new StringBuffer();
      while (matcher.find()) {
        matcher.appendReplacement(buf, matcher.group().equals("<") ? "<b>[</b>" : "<b>]</b>");
      }
      matcher.appendTail(buf);
      output.write(buf.toString());
    }
  }

  private String renderBuildPage(ExtendedChoiceParameterDefinition definition) throws Exception {
    FreeStyleProject project = r.createFreeStyleProject();
    project.addProperty(new ParametersDefinitionProperty(definition));
    JenkinsRule.WebClient wc = r.createWebClient()
        .withJavaScriptEnabled(false)
        .withThrowExceptionOnFailingStatusCode(false);
    HtmlPage page = wc.getPage(project, "build?delay=0sec");
    return page.getWebResponse().getContentAsString();
  }

  @Test
  public void escapesRadioChoiceValuesAndDescriptions() throws Exception {
    String valuePayload = "<img src=x onerror=alert('value')>";
    String descriptionPayload = "<svg onload=alert('description')>";
    String html = renderBuildPage(createDefinition("radio",
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_RADIO,
        valuePayload, descriptionPayload));

    assertFalse(html.contains(valuePayload), html);
    assertFalse(html.contains(descriptionPayload), html);
    assertTrue(html.contains("&lt;img src=x onerror=alert(&#039;value&#039;)&gt;")
        || html.contains("&lt;img src=x onerror=alert('value')&gt;"), html);
    assertTrue(html.contains("&lt;svg onload=alert"), html);
  }

  @Test
  public void escapesCheckboxChoiceValuesAndDescriptions() throws Exception {
    String valuePayload = "<img src=x onerror=alert('value')>";
    String descriptionPayload = "<svg onload=alert('description')>";
    String html = renderBuildPage(createDefinition("checkbox",
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_CHECK_BOX,
        valuePayload, descriptionPayload));

    assertFalse(html.contains(valuePayload), html);
    assertFalse(html.contains(descriptionPayload), html);
    assertTrue(html.contains("&lt;img src=x onerror=alert"), html);
    assertTrue(html.contains("&lt;svg onload=alert"), html);
  }

  @Test
  public void doesNotInjectParameterNameIntoRadioOrCheckboxScripts() throws Exception {
    String namePayload = "p\");alert('name');//";
    for (String type : new String[] {
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_RADIO,
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_CHECK_BOX}) {
      String html = renderBuildPage(createDefinition(namePayload, type, "value1", "value2"));
      assertFalse(html.contains(namePayload), html);
    }
  }

  @Test
  public void escapesParameterNameAndFormatsDescription() throws Exception {
    String name = "<param name>";
    String description = "<param description>";
    r.jenkins.setMarkupFormatter(new TestMarkupFormatter());
    ExtendedChoiceParameterDefinition definition = createDefinition(name,
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_TEXT_BOX, "value", null, description,
        "value");
    FreeStyleProject project = r.createFreeStyleProject();
    project.addProperty(new ParametersDefinitionProperty(definition));

    JenkinsRule.WebClient wc = r.createWebClient()
        .withJavaScriptEnabled(false)
        .withThrowExceptionOnFailingStatusCode(false);
    HtmlPage page = wc.getPage(project, "build?delay=0sec");
    String html = page.getWebResponse().getContentAsString();
    assertTrue(html.contains("&lt;param name&gt;"), html);
    assertFalse(html.contains("<param name>"), html);
    assertTrue(html.contains("<b>[</b>param description<b>]</b>"), html);
    assertFalse(html.contains("<param description>"), html);

    ExtendedChoiceParameterValue parameterValue = new ExtendedChoiceParameterValue(name, "value");
    parameterValue.setDescription(description);
    FreeStyleBuild build = project.scheduleBuild2(0,
        new ParametersAction(parameterValue)).get();
    r.assertBuildStatusSuccess(build);
    page = wc.getPage(build, "parameters/");
    html = page.getWebResponse().getContentAsString();
    assertTrue(html.contains("&lt;param name&gt;"), html);
    assertFalse(html.contains("<param name>"), html);
    assertTrue(html.contains("<b>[</b>param description<b>]</b>"), html);
    assertFalse(html.contains("<param description>"), html);
  }

  @Test
  public void escapesJsonParameterValueOnParametersPage() throws Exception {
    String namePayload = "p\");alert('name');//";
    String valuePayload = "</script><script>alert('value')</script>";
    ExtendedChoiceParameterDefinition definition = createDefinition(namePayload,
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_JSON, null, null);
    FreeStyleProject project = r.createFreeStyleProject();
    project.addProperty(new ParametersDefinitionProperty(definition));
    FreeStyleBuild build = project.scheduleBuild2(0,
        new ParametersAction(new ExtendedChoiceParameterValue(namePayload, valuePayload))).get();
    r.assertBuildStatusSuccess(build);

    JenkinsRule.WebClient wc = r.createWebClient()
        .withJavaScriptEnabled(false)
        .withThrowExceptionOnFailingStatusCode(false);
    HtmlPage page = wc.getPage(build, "parameters/");
    String html = page.getWebResponse().getContentAsString();
    assertFalse(html.contains(namePayload), html);
    assertFalse(html.contains("</script><script>alert('value')"), html);
  }

  @Test
  public void doesNotInjectParameterNameIntoMultiLevelScript() throws Exception {
    java.io.File allowedDir = new java.io.File(r.jenkins.getRootDir(), "allowed-files");
    Files.createDirectories(allowedDir.toPath());
    java.io.File tsv = new java.io.File(allowedDir, "levels.tsv");
    Files.write(tsv.toPath(), "col1\tcol2\nA\tB\n".getBytes(StandardCharsets.UTF_8));
    ExtendedChoiceParameterConfiguration.get().setAllowedFileBaseDir(allowedDir.getAbsolutePath());

    String namePayload = "p\");alert('name');//";
    ExtendedChoiceParameterDefinition definition = new ExtendedChoiceParameterDefinition(
        namePayload, ExtendedChoiceParameterDefinition.PARAMETER_TYPE_MULTI_LEVEL_SINGLE_SELECT,
        "col1", null, tsv.getAbsolutePath(), null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, false, false, 5, null, ",");
    String html = renderBuildPage(definition);
    assertFalse(html.contains(namePayload), html);
  }

  @Test
  public void rendersJsonEditorSafely() throws Exception {
    String script = "return [theme: 'html', schema: [:]]";
    ScriptApproval.get().preapprove(script, GroovyLanguage.get());
    String namePayload = "p\");alert('name');//";
    ExtendedChoiceParameterDefinition definition = new ExtendedChoiceParameterDefinition(
        namePayload, ExtendedChoiceParameterDefinition.PARAMETER_TYPE_JSON, null, null,
        null, script, null, null, null, null,
        null, null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        null, "if (editor && valueInput) { valueInput.value = '&'; }", false, false, 5, null,
        ",");
    String html = renderBuildPage(definition);
    assertFalse(html.contains(namePayload), html);
    assertTrue(html.contains("JSONEditor"), html);
    assertTrue(html.contains("if (editor && valueInput)"), html);
  }
}
