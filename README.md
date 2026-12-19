# Extended Choice Parameter Plugin

[![Build Status](https://ci.jenkins.io/buildStatus/icon?job=Plugins%2Fextended-choice-parameter-plugin%2Fmain)](https://ci.jenkins.io/job/Plugins/job/extended-choice-parameter-plugin/job/main/)<br/>
[![Contributors](https://img.shields.io/github/contributors/jenkinsci/extended-choice-parameter-plugin.svg?color=blue)](https://github.com/jenkinsci/extended-choice-parameter-plugin/graphs/contributors)<br/>
[![Jenkins Plugin Installs](https://img.shields.io/jenkins/plugin/i/extended-choice-parameter.svg?color=blue&label=installations)](https://plugins.jenkins.io/extended-choice-parameter)<br/>
[![Plugin](https://img.shields.io/jenkins/plugin/v/extended-choice-parameter.svg)](https://plugins.jenkins.io/extended-choice-parameter)<br/>

The `extended-choice-parameter-plugin` adds several choice parameter types to Jenkins,
including single select, multi select, radio buttons, check boxes, multi-level selects,
text boxes, hidden parameters, and a JSON editor parameter. The parameters can be
populated from inline values, Java properties files, Groovy scripts, or JSON editor
configuration.

## Contents

- [Requirements](#requirements)
- [Quick start](#quick-start)
- [Secure file access](#secure-file-access)
- [Parameter types](#parameter-types)
- [Value sources and precedence](#value-sources-and-precedence)
- [Multi-level parameter files](#multi-level-parameter-files)
- [Groovy scripting](#groovy-scripting)
- [JSON parameter type](#json-parameter-type)
- [Parameter reference](#parameter-reference)
- [Examples](#examples)
- [Security notes](#security-notes)
- [Alternatives](#alternatives)
- [Development](#development)
- [Contributing](#contributing)
- [License](#license)

## Requirements

- Jenkins `2.580.3` or later.
- Java 21 or later (Java 21 and Java 25 are tested in CI).

## Quick start

Configure a **Single Select** parameter in a job:

- **Name:** `ENVIRONMENT`
- **Description:** `Target environment`
- **Type:** `Single Select`
- **Value:** `dev,staging,prod`
- **Default Value:** `dev`

The selected value is exposed to the build as a normal Jenkins parameter.

For multi-value parameters, selected values are joined with
`multiSelectDelimiter` (default `,`). For single-select and radio-button
defaults, if a Groovy script returns multiple values, the first value is used.

## Secure file access

File-based parameter sources are restricted to an administrator-configured
directory. Configure it under:

**Manage Jenkins → Configure System → Extended Choice Parameter → Allowed file base directory**

Use a dedicated absolute directory, for example:

```text
/var/jenkins_home/extended-choice-parameter
```

Create the directory and make it readable by the Jenkins process user:

```bash
sudo install -d -o jenkins -g jenkins /var/jenkins_home/extended-choice-parameter

sudo tee /var/jenkins_home/extended-choice-parameter/choices.properties >/dev/null <<'EOF'
prop1=a,b,c
prop2=1,2,3
EOF
```

Then configure a parameter using a path relative to the base directory:

- **Property File:** `choices.properties`
- **Property Key:** `prop1`

The equivalent absolute path inside the base directory also works:

```text
/var/jenkins_home/extended-choice-parameter/choices.properties
```

### File access rules

- Property files, multi-level TSV files, Groovy script files, and JavaScript
  files must resolve to regular files inside the configured base directory.
- Relative paths are resolved relative to the base directory. Absolute paths
  are accepted only when they point inside the base directory.
- Path traversal and symlink escapes outside the base directory are rejected.
- Paths are checked after Jenkins job environment variables are expanded, so
  the expanded path must still be inside the base directory.
- If **Allowed file base directory** is empty, all file-based parameter sources
  are disabled.
- The base directory is used for reading files only. The plugin does not write
  generated files into it.
- Do not set the base directory to `$JENKINS_HOME`, `/`, or another directory
  containing sensitive Jenkins files. Use a dedicated directory.
- The global setting expects a literal filesystem path and does not expand
  variables.

### Migration from older versions

Older versions accepted arbitrary filesystem paths in file-based fields. After
upgrading, move or copy those files into the configured base directory, update
the parameter paths (or use relative paths), and make sure the Jenkins process
user can read them.

## Parameter types

| Type | Value | Description |
| --- | --- | --- |
| `Single Select` (`PT_SINGLE_SELECT`) | One selected value | Dropdown list. |
| `Multi Select` (`PT_MULTI_SELECT`) | Multiple selected values joined by `multiSelectDelimiter` | Multi-line selection list. |
| `Radio Buttons` (`PT_RADIO`) | One selected value | List of radio buttons. |
| `Check Boxes` (`PT_CHECKBOX`) | Multiple selected values joined by `multiSelectDelimiter` | List of check boxes. |
| `Text Box` (`PT_TEXTBOX`) | Free-form text | Text input initialized from the effective default value. |
| `Hidden` (`PT_HIDDEN`) | Hidden value | Hidden input initialized from the effective default value. |
| `Multi-Level Single Select` (`PT_MULTI_LEVEL_SINGLE_SELECT`) | One leaf selection | Cascading dropdowns populated from a tab-delimited file. |
| `Multi-Level Multi Select` (`PT_MULTI_LEVEL_MULTI_SELECT`) | Multiple leaf selections | Cascading dropdowns with a "Select another..." button. |
| `JSON` (`PT_JSON`) | JSON text | JSON editor generated from Groovy-provided options. |

## Value sources and precedence

A parameter's choices are resolved in this order:

1. `propertyFile` + `propertyKey` (both must be non-blank)
2. `groovyScript`
3. `groovyScriptFile`
4. `value`

Only the first applicable source is used. Default values and value descriptions
use the same precedence with their corresponding `default*` and `description*`
fields.

### Property files

For basic parameter types, `propertyFile` is a Java properties file containing
comma-separated choices after each key:

```properties
prop1=a,b,c,d,e
prop2=1,2,3,4
```

Set `propertyKey` to `prop1` or `prop2` to select the corresponding choices.

For multi-level parameter types, `propertyFile` is a tab-delimited file instead;
see [Multi-level parameter files](#multi-level-parameter-files).

## Multi-level parameter files

Multi-level parameters use a UTF-8, tab-delimited file. The first row is a
header containing column names, followed by one or more data rows. At least
two rows are required.

```text
genome	source	cell
HG18	Diffuse large B-cell lymphoma	LY1
HG18	Multiple Myeloma	MM1S
ZZ23	Neuroblastoma	BE2C
```

Set `value` to the comma-separated header column names in level order:

```text
genome,source,cell
```

Column names must match the header row exactly; extra spaces are not trimmed.
Each level shows the distinct values from its column, followed by the
appropriate choices for the selected parent values.

## Groovy scripting

Groovy scripts can generate choices, default values, or descriptions. All
Groovy scripts must be approved on the Jenkins **In-process Script Approval**
page before they execute. Unapproved scripts are not run and a warning is shown
on the parameter page.

A script can return:

- a `String` containing comma-separated values,
- a `String[]`, or
- a `List` of values.

Lists and arrays are joined with `multiSelectDelimiter` for multi-valued
contexts; single-valued defaults use the first element.

### Bindings

`bindings` is a Java properties-format string whose entries are exposed as
Groovy variables:

```properties
region=us-east-1
team=platform
```

The script always has access to a `jenkins` variable containing the Jenkins
instance. When `projectName` is set and refers to an existing project, the
script also receives `currentProject`.

### Groovy classpath

`groovyClasspath` is a semicolon-separated list of classpath entries. Classpath
entries and class directories require Script Security approval as well.

## JSON parameter type

The `JSON` parameter type renders the
[json-editor](https://github.com/jdorn/json-editor) form. Its configuration is
provided by a Groovy script or Groovy script file that returns a map of options,
including a `schema` describing the form.

Example Groovy configuration:

```groovy
return [
    theme: 'html',
    iconlib: 'fontawesome4',
    schema: [
        type: 'object',
        title: 'Deployment',
        properties: [
            environment: [
                type: 'string',
                enum: ['dev', 'staging', 'prod']
            ]
        ]
    ]
]
```

Supported `theme` values are `html`, `bootstrap2`, `bootstrap3`, `foundation3`,
`foundation4`, `foundation5`, and `jqueryui`. Supported `iconlib` values are
`foundation2`, `foundation3`, `fontawesome3`, and `fontawesome4`.

### JavaScript hook

`javascript` or `javascriptFile` can provide additional browser-side JavaScript.
The script is executed after the JSON editor is created and receives two
variables:

- `editor` — the `JSONEditor` instance
- `valueInput` — the hidden input holding the JSON value

This code runs in users' browsers. Configure it only as trusted configuration.

### Saving JSON parameters to files

When `saveJSONParameterToFile` is enabled for a JSON parameter, the selected
value is written to:

```text
$JENKINS_HOME/jobs/<job>/builds/<build>/parameters/<safe-name>.json
```

and, when the build has a workspace:

```text
<workspace>/parameters/<safe-name>.json
```

The parameter resolves to the workspace file path when a workspace is
available; otherwise it resolves to the controller file path. Safe filenames
are kept as-is when they match `[A-Za-z0-9._-]+` (and are not `.` or `..`);
other parameter names are replaced with a hash-based `ecp-<md5>` name.

## Parameter reference

### Common conventions

- **File paths** — `propertyFile`, `defaultPropertyFile`, `descriptionPropertyFile`,
  `groovyScriptFile`, `defaultGroovyScriptFile`, `descriptionGroovyScriptFile`, and
  `javascriptFile` must resolve to regular files inside the configured allowed base
  directory. Paths are expanded with job environment variables and validated after
  expansion; traversal and symlink escapes are rejected. These files are read-only
  inputs for the plugin.
- **Property files** — `propertyFile` is a Java properties file for basic parameter
  types and a tab-delimited file for multi-level parameter types. Set the matching
  `*PropertyKey` to select a key from a properties file.
- **Groovy fields** — `groovyScript`, `groovyScriptFile`, `defaultGroovyScript`,
  `defaultGroovyScriptFile`, `descriptionGroovyScript`, and
  `descriptionGroovyScriptFile` require Script Security approval. Scripts may return
  a `String`, a `String[]`, or a `List`.
- **Bindings** — `bindings`, `defaultBindings`, and `descriptionBindings` use Java
  properties syntax (`key=value`) and expose the entries as Groovy variables.
- **Classpath** — `groovyClasspath`, `defaultGroovyClasspath`, and
  `descriptionGroovyClasspath` are semicolon-separated classpath entries.
- **Precedence** — choices use the first non-blank source in this order:
  `propertyFile` + `propertyKey`, `groovyScript`, `groovyScriptFile`, `value`.
  Default values and descriptions follow the same order with their corresponding
  `default*` and `description*` fields.
- **UI names** — in the configuration UI, the inline choice field is shown as
  *Value* (`propertyValue` in the form) and the default value field as
  *Default Value* (`defaultPropertyValue` in the form); their Java/XML names are
  `value` and `defaultValue`.

### Core parameter fields

| Field | Description |
| --- | --- |
| `name` | Parameter name; also the variable name exposed to builds. |
| `description` | Parameter description shown on parameter pages, formatted with the configured Jenkins markup formatter. |
| `type` | Parameter type; see [Parameter types](#parameter-types). |
| `value` | Comma-separated inline choices for basic types, or the comma-separated header column names defining level order for multi-level types. |
| `quoteValue` | When true, values are wrapped in double quotes. |
| `visibleItemCount` | Number of visible items for multi-select and radio/checkbox lists; defaults to `5` when `0`. |
| `multiSelectDelimiter` | Delimiter used to join multiple selections and Groovy list/array values; defaults to `,` when empty. |
| `projectName` | Jenkins project used for variable expansion and the `currentProject` Groovy binding; normally set to the current job name by the UI. |

### Choice source fields

| Field | Description |
| --- | --- |
| `propertyFile` | Java properties file for basic types, or tab-delimited file for multi-level types. Must be inside the allowed base directory. |
| `propertyKey` | Key to read from `propertyFile` for basic types. |
| `groovyScript` | Inline Groovy script that generates choices. Requires Script Security approval. |
| `groovyScriptFile` | File containing a Groovy script that generates choices. Must be inside the allowed base directory and requires Script Security approval. |
| `bindings` | Java properties-format variables exposed to `groovyScript` or `groovyScriptFile`. |
| `groovyClasspath` | Semicolon-separated classpath entries for the Groovy script. |

### Default and description fields

The default and description fields mirror the choice source fields:

| Purpose | Inline | Property file | Groovy script | Groovy file |
| --- | --- | --- | --- | --- |
| Choices | `value` | `propertyFile` + `propertyKey` | `groovyScript` | `groovyScriptFile` |
| Default value | `defaultValue` | `defaultPropertyFile` + `defaultPropertyKey` | `defaultGroovyScript` | `defaultGroovyScriptFile` |
| Value descriptions | `descriptionPropertyValue` | `descriptionPropertyFile` + `descriptionPropertyKey` | `descriptionGroovyScript` | `descriptionGroovyScriptFile` |

| Purpose | Bindings | Classpath |
| --- | --- | --- |
| Default value | `defaultBindings` | `defaultGroovyClasspath` |
| Value descriptions | `descriptionBindings` | `descriptionGroovyClasspath` |

Notes:

- `defaultValue` is the initial selection. For multi-select parameters it can
  be a comma-separated string.
- `descriptionPropertyValue` is a comma-separated list paired positionally with
  the comma-separated effective choices. If fewer descriptions are provided,
  choices without an entry fall back to displaying their value.
- Default and description Groovy scripts have the same approval, bindings, and
  classpath rules as choice scripts.
- For single-select and radio-button defaults, a script returning multiple
  values uses the first value.

### JSON-only fields

| Field | Description |
| --- | --- |
| `javascript` | Inline JavaScript executed after the JSON editor is initialized. Receives `editor` and `valueInput`; see [JavaScript hook](#javascript-hook). |
| `javascriptFile` | File containing the JSON editor JavaScript. Must be inside the allowed base directory. When both fields are set, `javascript` takes precedence. |
| `saveJSONParameterToFile` | Boolean; when true for a `JSON` parameter, saves the selected value to the build parameters directory and workspace as described in [Saving JSON parameters to files](#saving-json-parameters-to-files). |

## Examples

### Property-file backed single select

Allowed base directory:

```text
/var/jenkins_home/extended-choice-parameter
```

`choices.properties`:

```properties
environments=dev,staging,prod
```

Parameter configuration:

```text
Name: ENVIRONMENT
Type: Single Select
Property File: choices.properties
Property Key: environments
Default Value: dev
```

### Groovy-backed multi select

```groovy
return ['linux', 'windows', 'macos']
```

Parameter configuration:

```text
Name: AGENTS
Type: Multi Select
Groovy Script: return ['linux', 'windows', 'macos']
Multi Select Delimiter: ,
```

### Multi-level select

`levels.tsv`:

```text
genome	source	cell
HG18	Diffuse large B-cell lymphoma	LY1
HG18	Multiple Myeloma	MM1S
ZZ23	Neuroblastoma	BE2C
```

Parameter configuration:

```text
Name: SAMPLE
Type: Multi-Level Single Select
Property File: levels.tsv
Value: genome,source,cell
```

## Security notes

- File-based sources are confined to the administrator-configured base
  directory.
- Groovy scripts require Script Security approval.
- JSON editor JavaScript runs in the browser and should only be configured by
  trusted administrators.
- Report security issues according to the
  [Jenkins security reporting policy](https://www.jenkins.io/security/reporting/).

## Alternatives

Other parameter plugins include:

- [Json Editor Parameter](https://plugins.jenkins.io/json-editor-parameter/)
- [Active Choices](https://plugins.jenkins.io/uno-choice/)
- [Extensible Choice](https://plugins.jenkins.io/extensible-choice-parameter/)
- [Editable Choice](https://plugins.jenkins.io/editable-choice/)

## Development

Requirements:

- JDK 21 or JDK 25
- Maven

Run the build and tests with:

```bash
mvn clean verify
```

The plugin uses the Jenkins `2.580.3` LTS baseline and imports the
`bom-2.580.x` dependency management.

## Contributing

Refer to the
[contribution guidelines](https://github.com/jenkinsci/.github/blob/master/CONTRIBUTING.md).

## License

Licensed under MIT, see [LICENSE](LICENSE.md).
