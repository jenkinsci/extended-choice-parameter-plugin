package com.cwctravel.hudson.plugins.extended_choice_parameter;

import hudson.Extension;
import hudson.Util;
import hudson.model.Descriptor.FormException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import jenkins.model.GlobalConfiguration;
import jenkins.model.Jenkins;
import net.sf.json.JSONObject;
import org.apache.commons.lang.StringUtils;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.StaplerRequest2;

@Extension
public class ExtendedChoiceParameterConfiguration extends GlobalConfiguration {
  private String allowedFileBaseDir;

  public ExtendedChoiceParameterConfiguration() {
    load();
  }

  public static ExtendedChoiceParameterConfiguration get() {
    return GlobalConfiguration.all().get(ExtendedChoiceParameterConfiguration.class);
  }

  @Override
  public String getDisplayName() {
    return Messages.ExtendedChoiceParameterConfiguration_DisplayName();
  }

  public String getAllowedFileBaseDir() {
    return allowedFileBaseDir;
  }

  @DataBoundSetter
  public void setAllowedFileBaseDir(String allowedFileBaseDir) {
    this.allowedFileBaseDir = Util.fixEmptyAndTrim(allowedFileBaseDir);
  }

  @Override
  public boolean configure(StaplerRequest2 req, JSONObject json) throws FormException {
    if (!Jenkins.get().hasPermission(Jenkins.ADMINISTER)) {
      return false;
    }
    req.bindJSON(this, json);
    save();
    return true;
  }

  /**
   * Resolves a configured file path and verifies that it is a regular file inside the
   * administrator-configured allowed base directory.
   */
  static Path resolveAllowedFile(String filePath) throws IOException {
    ExtendedChoiceParameterConfiguration config = get();
    String baseDir = config == null ? null : config.getAllowedFileBaseDir();
    if (StringUtils.isBlank(baseDir)) {
      throw new IOException(Messages.ExtendedChoiceParameterDefinition_FileAccessDisabled());
    }

    Path configuredBase;
    Path realBase;
    try {
      configuredBase = Paths.get(baseDir).toAbsolutePath().normalize();
      realBase = configuredBase.toRealPath();
    } catch (InvalidPathException | IOException e) {
      throw new IOException(Messages.ExtendedChoiceParameterDefinition_FileAccessDisabled(), e);
    }
    if (!Files.isDirectory(realBase)) {
      throw new IOException(Messages.ExtendedChoiceParameterDefinition_FileAccessDisabled());
    }

    Path requested;
    try {
      requested = Paths.get(filePath);
    } catch (InvalidPathException e) {
      throw new IOException(
          String.format(Messages.ExtendedChoiceParameterDefinition_FileDoesntExist(), filePath), e);
    }

    Path resolved = requested.isAbsolute()
        ? requested.normalize()
        : configuredBase.resolve(requested).normalize();
    if (!resolved.startsWith(configuredBase) && !resolved.startsWith(realBase)) {
      throw new IOException(
          String.format(Messages.ExtendedChoiceParameterDefinition_FileAccessDenied(), filePath));
    }

    Path realFile;
    try {
      realFile = resolved.toRealPath();
    } catch (IOException e) {
      throw new IOException(
          String.format(Messages.ExtendedChoiceParameterDefinition_FileDoesntExist(), filePath), e);
    }
    if (!realFile.startsWith(realBase)) {
      throw new IOException(
          String.format(Messages.ExtendedChoiceParameterDefinition_FileAccessDenied(), filePath));
    }
    if (!Files.isRegularFile(realFile)) {
      throw new IOException(
          String.format(Messages.ExtendedChoiceParameterDefinition_FileDoesntExist(), filePath));
    }
    return realFile;
  }
}
