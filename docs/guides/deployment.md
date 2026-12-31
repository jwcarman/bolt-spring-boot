---
description: Run the app behind Spring Security or a context path, and keep the tokens of every workspace that installs it.
---
# Deployment

## Spring Security

Spring Security blocks Slack's requests until you let them through: they carry no login and no CSRF
token. Bolt checks Slack's signature on every request to the events path, so permitting it is safe.

```java
@Bean
@Order(1)
SecurityFilterChain slackSecurity(HttpSecurity http) throws Exception {
  return http.securityMatcher("/slack/**")
      .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
      .csrf(csrf -> csrf.ignoringRequestMatchers("/slack/events"))
      .build();
}
```

Adjust the paths if you changed `slack.events-path` or the OAuth ones. In OAuth mode this lets anyone
open the install page; Slack asks the person to log in and approve.

## Context path

Under a context path, every URL you give Slack starts with it. With
`server.servlet.context-path=/tools` they are `https://your-domain/tools/slack/events` and
`https://your-domain/tools/slack/oauth_redirect`.

## Storing installations

In OAuth mode Bolt runs the whole flow: the install page, the redirect, and finding the right token
for each request. It keeps the tokens in files on the local disk, which suits development only: a
second instance can't see them, and a new container loses them.

For production, define an `InstallationService` bean, and the starter hands it to Bolt. Bolt has one
for Amazon S3, `AmazonS3InstallationService`; for a database, write your own. Take care that it:

- finds the bot of an organization-wide installation, where there is an enterprise ID but no team ID
- keeps the bot's token apart from the token of each user who installed the app
- really deletes in `deleteBot` and `deleteInstaller`
- encrypts the tokens

An `OAuthStateService` bean is used too. The default keeps the state in a browser cookie, which works
with several instances.

Bolt deletes the tokens of a workspace that uninstalls the app only if you ask it to, and subscribe
to Slack's `app_uninstalled` and `tokens_revoked` events:

```java
@Bean
SlackAppCustomizer tokenRevocation() {
  return app -> app.enableTokenRevocationHandlers();
}
```
