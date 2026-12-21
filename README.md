# bootcheck

Is your Spring Boot app ready for containers and production? Find out in 2 seconds.

bootcheck reads your pom.xml, application.yml and Dockerfile and tells you what will
hurt in production: missing health probes, no graceful shutdown, a container running
as root, secrets in config. No running app, no network, no JVM needed.

![demo](docs/demo.gif)

## Install
Download a binary for Linux or Windows from Releases.

## Usage
bootcheck scan .
bootcheck scan . --format=sarif --fail-on=error   # in CI
bootcheck explain BC-C01

## Rules
| ID | What it checks | Severity |
|----|----------------|----------|
| BC-H01 | Actuator is on the classpath | ERROR |
| ... | ... | ... |

## GitHub Action
- uses: <your-login>/bootcheck-action@v0

## Contributing
Adding a rule takes about 30 minutes. See CONTRIBUTING.md.

## License
Apache-2.0
