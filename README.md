# JUnit Locale Extension

JUnit 5 test template extension that re-runs a test for each provided locale and temporarily sets `Locale.getDefault()` accordingly.

## Usage

Add the JitPack repository and the dependency (use a git tag or commit hash, e.g. `1.0.0`):

Add it in your settings.gradle.kts at the end of repositories:
```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

dependencies {
    testImplementation("com.github.no3x:junit-locale-extension:TAG")
}
```

Annotate a test template with `@WithLocale` to have it executed once per language tag:

```kotlin
class WithLocaleExtensionTest {

    @TestTemplate
    @WithLocale("de-DE", "en-US")
    fun `default locale matches parameter`(localeTag: String) {
        assertEquals(Locale.getDefault().toLanguageTag(), localeTag)
    }

    @TestTemplate
    @WithLocale("fr-FR")
    fun `works with Locale parameter`(locale: Locale) {
        assertEquals("fr", locale.language)
    }
}
```

You can also annotate the test class to apply the extension (and the same set of locales) to multiple `@TestTemplate` methods:

```kotlin
@WithLocale("de-DE", "en-US")
class ClassLevelWithLocaleExtensionTest {
    @TestTemplate
    fun `class level annotation provides locales`(locale: Locale) { /* ... */ }
}
```

If no tags are provided, the current default locale is used once.

When a test template has more than one `String` or `Locale` parameter, identify
the parameter to receive the configured locale by starting its name with `locale`:

```kotlin
@TestTemplate
@WithLocale("de-DE")
fun `uses another String parameter`(locale: Locale, input: String) {
    // `input` can be supplied by another ParameterResolver.
}
```

Without exactly one parameter starting with `locale` in this situation, the
extension fails with a `ParameterResolutionException` instead of guessing.

`@ValueSource` can be used on the same `@TestTemplate`. With one non-locale
parameter, each source value is run for every locale. With multiple non-locale
parameters, the number of source values must match the number of those
parameters; they are supplied as one argument tuple for each locale.

## Local development

```bash
./gradlew test
```

Artifacts `sourcesJar` and `javadocJar` are published via the `mavenJava` publication for JitPack compatibility.

## Releases

Create and push a semantic-version tag prefixed with `v`, for example `v0.1.1`.
The release workflow verifies the build, publishes artifacts to Maven Local as a
packaging check, creates a GitHub Release with JARs, sources, Javadoc, POM, and
checksums, and makes the tag available to JitPack. The dependency version does
not need a manual Gradle change: the workflow derives it from the tag.

## License

MIT License – see [LICENSE](LICENSE).
