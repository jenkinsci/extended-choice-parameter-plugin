package com.cwctravel.hudson.plugins.extended_choice_parameter;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.model.ParametersDefinitionProperty;
import org.htmlunit.html.HtmlPage;
import org.junit.Rule;
import org.junit.Test;
import org.jvnet.hudson.test.JenkinsRule;

public class ExtendedChoiceParameterXssTest {
  @Rule
  public JenkinsRule r = new JenkinsRule();

  private static ExtendedChoiceParameterDefinition createDefinition(String name, String type,
      String value, String descriptionPropertyValue) {
    return new ExtendedChoiceParameterDefinition(name, type, value, null,
        null, null, null, null, null, null,
        null, null, null, null, null, null, null,
        descriptionPropertyValue, null, null, null, null, null, null,
        null, null, false, false, 5, null, ",");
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

    assertFalse(html, html.contains(valuePayload));
    assertFalse(html, html.contains(descriptionPayload));
    assertTrue(html, html.contains("&lt;img src=x onerror=alert(&#039;value&#039;)&gt;")
        || html.contains("&lt;img src=x onerror=alert('value')&gt;"));
    assertTrue(html, html.contains("&lt;svg onload=alert"));
  }

  @Test
  public void escapesCheckboxChoiceValuesAndDescriptions() throws Exception {
    String valuePayload = "<img src=x onerror=alert('value')>";
    String descriptionPayload = "<svg onload=alert('description')>";
    String html = renderBuildPage(createDefinition("checkbox",
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_CHECK_BOX,
        valuePayload, descriptionPayload));

    assertFalse(html, html.contains(valuePayload));
    assertFalse(html, html.contains(descriptionPayload));
    assertTrue(html, html.contains("&lt;img src=x onerror=alert"));
    assertTrue(html, html.contains("&lt;svg onload=alert"));
  }

  @Test
  public void doesNotInjectParameterNameIntoRadioOrCheckboxScripts() throws Exception {
    String namePayload = "p\");alert('name');//";
    for (String type : new String[] {
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_RADIO,
        ExtendedChoiceParameterDefinition.PARAMETER_TYPE_CHECK_BOX}) {
      String html = renderBuildPage(createDefinition(namePayload, type, "value1", "value2"));
      assertFalse(html, html.contains(namePayload));
    }
  }
}
