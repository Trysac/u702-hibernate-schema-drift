# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Added SchemaDrift utility to compare Hibernate entity mappings with the database schema and report differences.
- Initial project structure from the factory utility template.
- Changed: `com.h2database:h2` is now `test` scope, so H2 is no longer shipped to library consumers.
