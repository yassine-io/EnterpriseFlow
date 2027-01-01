# EnterpriseFlow

EnterpriseFlow is a Java backend for an enterprise management platform. It runs
as one Spring Boot application with packages organized by business module.
This initial scaffold provides a health check and a database connection.
Business APIs, authentication, entities and business migrations are still pending.

## Technology stack

- Java 21 and Spring Boot 4.2.1, built with the Maven Wrapper
- Spring Web MVC for HTTP, Jakarta Bean Validation for input constraints
- Spring Data JPA with Hibernate and the PostgreSQL JDBC driver
- Flyway with PostgreSQL support for versioned schema migrations
- Spring Boot Actuator for health reporting
- Spring Boot Starter Test and an in-memory H2 database for tests

## Project structure

```text
src/main/java/com/enterpriseflow/
  EnterpriseFlowApplication.java
  auth/                 controller, service, repository, dto, mapper
  user/                 controller, service, repository, entity, dto, mapper
  employee/             controller, service, repository, entity, dto, mapper
  department/           controller, service, repository, entity, dto, mapper
  project/              controller, service, repository, entity, dto, mapper
  task/                 controller, service, repository, entity, dto, mapper
  notification/         controller, service, repository, entity, dto, mapper
  dashboard/            controller, service, dto
  common/               config, exception, response, util
src/main/resources/
  application.properties
  db/migration/         reserved for Flyway SQL migrations
src/test/java/com/enterpriseflow/
  EnterpriseFlowApplicationTests.java
```

Each `package-info.java` describes the intended responsibility of a package.
All modules share a single build and application entry point.

## Prerequisites

- JDK 21 with `JAVA_HOME` pointing to the JDK
- Internet access on the first build to download Maven and dependencies
- A running PostgreSQL instance for local startup

Use `./mvnw` on macOS or Linux and `.\mvnw.cmd` in Windows PowerShell.
Run commands from the repository root.

## Run locally

Create an empty PostgreSQL database and a dedicated login with permission to
connect and create objects in its schema. For example, with PostgreSQL's
command-line tools and a local account allowed to create roles and databases,
run the following commands. The first command prompts for the new password.

```sh
createuser --pwprompt enterprise_flow
createdb --owner=enterprise_flow enterprise_flow
```

Set these variables in the environment of the process that runs Spring Boot.

| Variable | Required value |
| --- | --- |
| `DB_URL` | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/enterprise_flow` |
| `DB_USERNAME` | PostgreSQL login for this database |
| `DB_PASSWORD` | Password for that login |

In Bash, enter the password at the hidden prompt.

```bash
export DB_URL=jdbc:postgresql://localhost:5432/enterprise_flow
export DB_USERNAME=enterprise_flow
read -rsp 'Database password: ' DB_PASSWORD && echo
export DB_PASSWORD
./mvnw spring-boot:run
```

In Windows PowerShell, use a credential prompt.

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/enterprise_flow'
$credential = Get-Credential -UserName enterprise_flow -Message 'PostgreSQL login'
$env:DB_USERNAME = $credential.UserName
$env:DB_PASSWORD = $credential.GetNetworkCredential().Password
.\mvnw.cmd spring-boot:run
```

Flyway initializes its schema history on startup. There are no business tables
yet. Hibernate validates mappings against the database and does not generate
the schema.

Open [the health endpoint](http://localhost:8080/actuator/health) or run
`curl http://localhost:8080/actuator/health` from another terminal. A healthy
application returns HTTP 200 with `"status": "UP"` in the JSON response.
Stop it with Ctrl+C.

## Verify the build

```sh
./mvnw clean verify
```

On Windows, run `.\mvnw.cmd clean verify`. The tests load the application
context, check JPA and Flyway, and call the health endpoint on a random port.
They use H2 in PostgreSQL compatibility mode and require no database credentials.
Use the local startup steps above to verify PostgreSQL connectivity separately.
