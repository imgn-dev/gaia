# Maven plugin

`gaia-maven-plugin` has two goals: `register-services`, for projects that run on the module path, and
`check-messages`, for projects with [messages in several languages](i18n.md).

It requires Maven 3.10.0 or later, and Java 25 or later: its descriptor declares both, so an older Maven refuses to
run it. With the [Maven Wrapper](https://maven.apache.org/tools/wrapper/), set `distributionUrl` to Maven 3.10.0 or
later.

## Registering service providers

An annotation processor can list the service providers it generates in `META-INF/services`, which `ServiceLoader`
reads on the class path. On the module path, `ServiceLoader` only finds the providers that `module-info.java` declares
with `provides`, which a processor cannot add. The `register-services` goal adds them to the compiled
`module-info.class`, after compilation:

```xml
<plugin>
  <groupId>be.imgn.gaia</groupId>
  <artifactId>gaia-maven-plugin</artifactId>
  <version>${gaia.version}</version>
  <executions>
    <execution>
      <goals>
        <goal>register-services</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

It runs in the `process-classes` phase:

- It reads every file in `META-INF/services` of the compiled classes, in the format of `ServiceLoader`: one provider
  per line, with `#` comments and blank lines ignored.
- For each service, the providers in its file replace those that `module-info.java` declares, if any. A file that
  lists no provider removes the service's `provides` directive, even one added by an earlier build. The `provides`
  directives of other services stay as they are.
- In a multi-release output, the `module-info.class` of each release in `META-INF/versions` gets the same directives.
- Running it again changes nothing, and it never writes to the sources.
- Each provider must be a class of the module, or the build fails: the JVM would refuse to start a module that
  provides a class it doesn't contain.
- Without `module-info.class`, it does nothing: on the class path, `ServiceLoader` reads `META-INF/services` itself.

The module still needs a `uses` directive where it calls `ServiceLoader.load`.

A processor built on [`gaia-processing`](processing.md#service-files) that relies on the goal calls
`skipModuleCheck(service)`, so that it doesn't warn about the missing `provides` directive.

### Parameters

| Parameter          | Property                     | Default                             | Description                                     |
|--------------------|------------------------------|-------------------------------------|-------------------------------------------------|
| `classesDirectory` |                              | `${project.build.outputDirectory}`  | The compiled classes, with `module-info.class`  |
| `services`         |                              | every file in `META-INF/services`   | The binary names of the services to register    |
| `skip`             | `gaia.registerServices.skip` | `false`                             | Whether to skip the goal                        |

To register only some services, list them. A listed service without a file in `META-INF/services` fails the build,
as a misspelled name would otherwise be ignored:

```xml
<configuration>
  <services>
    <service>com.example.Plugin</service>
  </services>
</configuration>
```

## Checking translations

The annotation processor of [`gaia-i18n`](i18n.md) checks the root file of each `@Messages` interface when it compiles
the interface. The other files, the translations, are read when the application runs. The `check-messages` goal
checks them in the build:

```xml
<plugin>
  <groupId>be.imgn.gaia</groupId>
  <artifactId>gaia-maven-plugin</artifactId>
  <version>${gaia.version}</version>
  <executions>
    <execution>
      <goals>
        <goal>check-messages</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

It runs in the `process-classes` phase. It finds the interfaces by the implementations the processor generates and
lists in `META-INF/services`, and reads, in the package of each, the files named after the interface and a locale,
such as `CartMessages_fr.properties`. The build fails if one of them has:

- a message that is no method of the interface;
- a message that is not a valid pattern, or that has a plural form its language does not have, as `few` in French;
- an argument that is not a parameter of the method, or a plural argument that is not a number;
- a name its locale is never read under, such as `CartMessages_FR.properties` for `CartMessages_fr.properties`.

A translation may leave messages out, which are then read from a less specific file. That is not an error; the
`warnOfMissing` parameter makes it a warning, for each message a locale gets from the root file.

Files in a format added with a [`MessageFileFormat`](i18n.md#other-file-formats) are checked when the format is among
the dependencies of the project, or of the plugin.

### Parameters

| Parameter          | Property                          | Default                            | Description                                             |
|--------------------|-----------------------------------|------------------------------------|---------------------------------------------------------|
| `classesDirectory` |                                   | `${project.build.outputDirectory}` | The compiled classes, with the files of the messages    |
| `warnOfMissing`    | `gaia.checkMessages.warnOfMissing` | `false`                            | Whether to warn of the messages a translation leaves to the root file |
| `skip`             | `gaia.checkMessages.skip`         | `false`                            | Whether to skip the goal                                |
