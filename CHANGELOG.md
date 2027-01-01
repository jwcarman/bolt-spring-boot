# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/), and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.5.0] - 2026-12-31

### Breaking changes

Only for code that uses the classes of `bolt-spring-boot-core` and `bolt-spring-boot-autoconfigure` directly, for example
without Spring Boot:

- The constructor of `AnnotationDrivenAppCustomizer` also takes the `Executor` that runs workflow functions
- The constructors of the `...ParameterBinding` classes for request values, such as `UserIdParameterBinding`, take the
  class of the request
- `MessageTextParameterBinding.supportsEvent` and `Types.newRecord` are gone
- The record `SlackProperties` has another component, `acknowledgeUnhandledEvents`

### Added

- Modal fields without an annotation. In a `@ViewSubmission` handler, a record gets all inputs, and any
  other parameter the input with its name: `onSubmit(@UserId String userId, String title)`.
  `@Form` still works, and is no longer needed
- `@Event` and `@Message` handlers can take the event itself, such as `AppMentionEvent`, instead of
  the `EventsApiPayload` around it
- Handlers for the IDs that match a pattern: `@BlockAction(pattern = "approve-.*")`, and the same for every
  other annotation with a command, action ID or callback ID. A handler for the exact ID goes first
- `@Function`: custom steps for Slack's Workflow Builder. The method's parameters are the step's inputs, and the
  record or `Map` it returns has the outputs. With `completesLater = true`, a step can wait for someone. See
  [Workflow steps](https://jwcarman.org/bolt-spring-boot/guides/workflow-steps/)
- `bolt-spring-boot-test`: `SlackSender.runFunction` runs such a step, and `MockSlack.awaitCall` waits for a call that the
  application makes in the background
- `bolt-spring-boot-test`: `SlackManifest` compares the app's manifest with the handlers, and writes one
  for them if there is none yet. See
  [Testing](https://jwcarman.org/bolt-spring-boot/guides/testing/#the-manifest)
- `bolt-spring-boot-test`: `@AutoConfigureMockSlack(manifest = "manifest.json")` fails a test when the
  application calls Slack without a scope for it
- A guide to [agents](https://jwcarman.org/bolt-spring-boot/guides/agents/), and an example of one
- An example app that opens support tickets from a form

### Changed

- Events that no handler matches are answered with status 200, as Slack asks, instead of 404, after which Slack
  sent them again. `slack.acknowledge-unhandled-events: false` brings the 404 back
- An application with `slack.bot-token: ${SLACK_BOT_TOKEN}` doesn't start without that variable, and names it. Before,
  it sent Slack the text `${SLACK_BOT_TOKEN}` as the token. In a native image, the same goes for the signing secret and the
  other credentials
- A `@Block` without a value stops the application from starting when the class was compiled without
  parameter names. Before, it failed when the modal was submitted

### Fixed

- `bolt-spring-boot-jdbc` finds the installation of a whole organization when Slack gives the organization's ID as
  the team's, as it does when it revokes tokens. Revoked tokens stayed in the database

## [0.4.0] - 2026-12-31

### Breaking changes

- Requires Java 25
- `bolt-spring-boot-starter` is now `bolt-http-spring-boot-starter`. Change the artifact ID
  in your build
- `bolt-spring-boot-autoconfigure` no longer brings in the web starter and Bolt's
  servlets. The HTTP starter does
- The properties of the OAuth installation are grouped under `slack.oauth`. The
  application's credentials, `slack.client-id` and `slack.client-secret` included, keep their names.

  | Before | Now |
  |---|---|
  | `slack.scope` | `slack.oauth.scope` |
  | `slack.user-scope` | `slack.oauth.user-scope` |
  | `slack.oauth-install-path` | `slack.oauth.install-path` |
  | `slack.oauth-redirect-uri-path` | `slack.oauth.redirect-uri-path` |
  | `slack.oauth-completion-url` | `slack.oauth.completion-url` |
  | `slack.oauth-cancellation-url` | `slack.oauth.cancellation-url` |

  As environment variables, `SLACK_SCOPE` and `SLACK_USER_SCOPE` become `SLACK_OAUTH_SCOPE` and
  `SLACK_OAUTH_USER_SCOPE`. Names such as `SLACK_OAUTH_INSTALL_PATH` stay as they are. Spring Boot's
  `spring-boot-properties-migrator` reports the old names at startup.
- The annotations moved from `org.jwcarman.slack.bolt.autoconfigure.annotations` to
  `org.jwcarman.slack.bolt.annotation`, and the parameter annotations from
  `...autoconfigure.annotations.bind` to `...annotation.bind`. To upgrade, replace
  `slack.bolt.autoconfigure.annotations` with `slack.bolt.annotation` in your imports.
- Handler scanning and parameter binding moved to a new module, `bolt-spring-boot-core`,
  which the starter brings in and which does not need Spring Boot. `SlackAppCustomizer` and
  `SlackHandlerInvocationException` are now in `org.jwcarman.slack.bolt.core`. To see handlers logged as
  they are registered, set that package to `DEBUG`.

### Added

- [Socket Mode](https://docs.slack.dev/apis/events-api/using-socket-mode): with
  `bolt-socket-spring-boot-starter` and `slack.app-token`, the application connects to Slack, and needs
  no web server, public URL or signing secret. When it stops, it lets running handlers finish.
  `slack.socket-mode.concurrency` limits how many run at the same time. It also works in a native
  image, and in tests with `@AutoConfigureMockSlack`
- `bolt-spring-boot-bom`, which sets one version for all modules
- `@Form` binds a record to all inputs of a modal, whichever blocks they are in. `@Block` on
  a component names its block
- A `@Block` parameter can be a single value, such as a `String` or an enum
- `${...}` property placeholders in the values of the handler annotations, such as
  `@SlashCommand("${myapp.commands.hello:/hello}")`
- Documentation site at <https://jwcarman.org/bolt-spring-boot/>, with the API docs of each release
- Descriptions for every `slack.*` property in the configuration metadata, shown by IDEs
- Releases carry a CycloneDX SBOM for each module and SLSA build provenance
- `@UserId`, `@TeamId` and `@ChannelId` work in `@Event` and `@Message` handlers
- `@Block` records can hold radio buttons, checkboxes and date-time pickers, and collections of
  converted values such as `Set<Priority>`
- An `App` or `AppConfig` bean replaces the starter's own, and still gets the annotated handlers
- In OAuth mode, `InstallationService` and `OAuthStateService` beans are used
- Beans, controllers included, can inject the `App`
- `bolt-spring-boot-jdbc`: keeps the installations of an app in OAuth mode in the application's
  database, encrypted by [Bulla](https://jwcarman.org/bulla/). Migratory or Liquibase can create its
  tables, or an SQL script. It is tested with PostgreSQL, MySQL and H2
- `bolt-spring-boot-test`: tests an application through Bolt without Slack. `@AutoConfigureMockSlack`
  adds a `SlackSender`, which sends signed commands, events and interactions, also as for an
  organization-wide installation, and a `MockSlack`, which records the calls to the Web API
- Applications can be compiled to GraalVM native images: the library brings the hints for handlers and
  for Bolt's own classes
- Example apps for OAuth and for Socket Mode, next to the one for a single workspace in
  `bolt-spring-boot-examples`
- A deployment guide: Spring Security, context paths, storing installations and native images

### Changed

- `SlackProperties` is a record
- Built with Spring Boot 4.2.1 and Slack SDK 1.61.0, which the starter now brings in. Spring Boot
  4.0 and Bolt for Java 1.48 still work.
- Unchecked exceptions, `IOException` and `SlackApiException` thrown by a handler reach Bolt as they
  are. Any other checked exception is the direct cause of the `SlackHandlerInvocationException`.
- These now stop the application from starting, instead of failing later or being ignored: two
  handlers for the same command, ID, event or pattern; a `@ViewSubmission` handler that returns a
  `String`; a handler that returns a primitive or asynchronous type; a parameter annotation the
  handler's request does not support; a `@Block` parameter that is neither a record nor convertible from a `String`;
  a blank `slack.signing-secret`; a signing secret with neither mode's credentials.
- `SlackAppCustomizer` beans run once all beans exist, rather than while the `App` is created.
- Each jar has an `Automatic-Module-Name`, and no package is split across jars.

### Fixed

- `@TeamId` has the workspace, not `null`, for interactions and events when the app is installed for a
  whole Enterprise organization
- The OAuth install and redirect pages work under a servlet context path
- With the properties of both modes set, the application starts, in single-team mode
- An application with several `ConversionService` beans starts
- Controllers and handler methods that are not public work
- Controllers behind a JDK proxy work, and annotations on the parameters of interface methods count
- An `@Event(MessageEvent.class)` handler no longer hides `@Message` handlers
- An input left empty in a modal is `null`, an empty collection or zero in a `@Block` record, instead
  of failing the submission
- `LocalDate` and `LocalTime` components of a `@Block` record no longer depend on how the
  application formats dates
- `@Block` records do not have to be public
- `@ChannelId` and the other parameter annotations give `null` when a request lacks the value, as a
  button in a modal lacks a channel, instead of failing

## [0.3.0] - 2026-04-04

### Added

- Flexible parameter injection for handler methods using binding annotations
- Universal binding annotations: `@UserId`, `@UserName`, `@TeamId`, `@ChannelId`, `@TriggerId`, `@ResponseUrl`
- Handler-specific binding annotations: `@CommandText`, `@ActionValue`, `@MessageText`
- `@Block` annotation for binding view submission state to Java records
- `@ActionId` annotation for overriding field-to-action-ID matching in `@Block` records
- Convention-based name matching (exact, kebab-case, snake_case, case-insensitive)
- Type coercion via Spring's `ConversionService`
- Flexible return types: `Response`, `String` (auto-ack with text), `void` (auto-ack), or any object (JSON serialization)
- Mixed parameter support: annotated params and raw request/context in the same method
- `ParameterBindingFactory` and `MethodBindingFactory` as Spring beans
- `@Block` binding of text, select, multi-select, datepicker, timepicker, file and rich text inputs

### Changed

- `AnnotationDrivenAppCustomizer` refactored to use `MethodBindingFactory` for handler registration
- Removed Mockito from tests — all tests use real Bolt SDK objects for full IDEA compatibility

## [0.2.2] - 2026-04-03

### Fixed

- Changed starter module from `pom` to `jar` packaging so consumers don't need `<type>pom</type>` in their dependency

## [0.2.1] - 2026-04-03

### Added

- Spring configuration metadata (`spring-configuration-metadata.json`) for IDE autocompletion and property documentation

### Changed

- Moved annotation processors to compiler plugin `annotationProcessorPaths` (removes unnecessary optional dependencies)

## [0.2.0] - 2026-04-03

### Added

- Single-team mode support via `slack.bot-token` property
- Auto-detection of mode based on which properties are present
- Startup logging indicating which mode is active

### Changed

- `SlackAutoConfiguration` refactored to use `@Conditional` inner classes for single-team vs OAuth mode
- `scope` and `user-scope` properties only applied in OAuth mode

## [0.1.0] - 2026-04-03

### Added

- `@SlackController` stereotype annotation for handler beans
- 13 handler annotations: `@SlashCommand`, `@Event`, `@BlockAction`, `@BlockSuggestion`, `@GlobalShortcut`, `@MessageShortcut`, `@ViewSubmission`, `@ViewClosed`, `@Message`, `@DialogSubmission`, `@DialogSuggestion`, `@DialogCancellation`, `@AttachmentAction`
- `SlackAutoConfiguration` with OAuth servlet registration and customizer discovery
- `SlackAppCustomizer` functional interface for programmatic `App` customization
- `SlackProperties` configuration bound to `slack.*` prefix
- `SlackHandlerInvocationException` for consistent error handling
- `AnnotationDrivenAppCustomizer` using `MethodIntrospector` for proxy-safe scanning
- Maven Central publishing via GitHub Actions
- CI with SonarCloud analysis and JaCoCo coverage

[Unreleased]: https://github.com/jwcarman/bolt-spring-boot/compare/0.5.0...HEAD
[0.5.0]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.5.0
[0.4.0]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.4.0
[0.3.0]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.3.0
[0.2.2]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.2.2
[0.2.1]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.2.1
[0.2.0]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.2.0
[0.1.0]: https://github.com/jwcarman/bolt-spring-boot/releases/tag/0.1.0
