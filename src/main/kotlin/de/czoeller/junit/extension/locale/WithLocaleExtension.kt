package de.czoeller.junit.extension.locale

import org.junit.jupiter.api.extension.*
import org.junit.jupiter.params.provider.ValueSource
import org.junit.platform.commons.PreconditionViolationException
import org.junit.platform.commons.support.AnnotationSupport
import java.util.*
import java.lang.reflect.Parameter
import java.util.stream.Stream
import kotlin.streams.asStream

/**
 * JUnit 5 extension that temporarily switches the default locale for a test method
 * annotated with [WithLocale]. For each language tag provided, the test is re-run
 * with that locale set as the default.
 */
class WithLocaleExtension : TestTemplateInvocationContextProvider {

    override fun supportsTestTemplate(context: ExtensionContext): Boolean =
        findWithLocaleAnnotation(context).isPresent

    override fun provideTestTemplateInvocationContexts(context: ExtensionContext): Stream<TestTemplateInvocationContext> {
        val annotation = findWithLocaleAnnotation(context).orElseThrow {
            PreconditionViolationException("@WithLocale must be present on the test method or class")
        }

        val languageTags = annotation.value
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .ifEmpty { sequenceOf(Locale.getDefault().toLanguageTag()) }

        val valueSourceArguments = valueSourceArguments(context)
        return languageTags
            .flatMap { tag ->
                valueSourceArguments?.asSequence()?.map { arguments ->
                    LocaleTemplateContext(tag, arguments) as TestTemplateInvocationContext
                } ?: sequenceOf(LocaleTemplateContext(tag))
            }
            .asStream()
    }

    private fun findWithLocaleAnnotation(context: ExtensionContext) =
        AnnotationSupport.findAnnotation(context.testMethod, WithLocale::class.java)
            .or { AnnotationSupport.findAnnotation(context.testClass, WithLocale::class.java) }

    private fun valueSourceArguments(context: ExtensionContext): List<Map<Int, Any>>? =
        AnnotationSupport.findAnnotation(context.testMethod, ValueSource::class.java)
            .map { source ->
                val values = listOfNotNull(
                    source.strings.takeIf { it.isNotEmpty() }?.toList(),
                    source.shorts.takeIf { it.isNotEmpty() }?.toList(),
                    source.bytes.takeIf { it.isNotEmpty() }?.toList(),
                    source.ints.takeIf { it.isNotEmpty() }?.toList(),
                    source.longs.takeIf { it.isNotEmpty() }?.toList(),
                    source.floats.takeIf { it.isNotEmpty() }?.toList(),
                    source.doubles.takeIf { it.isNotEmpty() }?.toList(),
                    source.chars.takeIf { it.isNotEmpty() }?.toList(),
                    source.booleans.takeIf { it.isNotEmpty() }?.toList(),
                    source.classes.takeIf { it.isNotEmpty() }?.toList()
                ).singleOrNull()?.map { it as Any }
                    ?: throw PreconditionViolationException("@ValueSource must declare exactly one non-empty value array")

                val parameters = context.requiredTestMethod.parameters
                val localeParameter = localeParameterFor(parameters)
                val valueParameters = parameters.withIndex().filter { it.value != localeParameter }
                when {
                    valueParameters.size == 1 -> values.map { value -> mapOf(valueParameters.single().index to value) }
                    valueParameters.size == values.size -> listOf(
                        valueParameters.zip(values).associate { (parameter, value) -> parameter.index to value }
                    )
                    else -> throw PreconditionViolationException(
                        "@ValueSource provides ${values.size} values, but the test has ${valueParameters.size} non-locale parameters."
                    )
                }
            }
            .orElse(null)

    private class LocaleTemplateContext(
        private val languageTag: String,
        private val valueSourceArguments: Map<Int, Any> = emptyMap()
    ) : TestTemplateInvocationContext {
        override fun getDisplayName(invocationIndex: Int): String =
            "locale=$languageTag" + valueSourceArguments.values.takeIf { it.isNotEmpty() }?.let { ", values=$it" }.orEmpty()

        override fun getAdditionalExtensions(): MutableList<Extension> = buildList {
            addAll(
                listOf(
                LocaleSettingCallback(languageTag),
                LocaleParameterResolver(languageTag)
                )
            )
            if (valueSourceArguments.isNotEmpty()) add(ValueSourceParameterResolver(valueSourceArguments))
        }.toMutableList()
    }

    private class LocaleSettingCallback(private val languageTag: String) : BeforeEachCallback, AfterEachCallback {
        override fun beforeEach(context: ExtensionContext) {
            val store = context.getStore(contextNamespace(context))
            // remember previous default Locale for this test invocation
            store.put(PREVIOUS_KEY, Locale.getDefault())
            Locale.setDefault(Locale.forLanguageTag(languageTag))
        }

        override fun afterEach(context: ExtensionContext) {
            val store = context.getStore(contextNamespace(context))
            val previous = store.remove(PREVIOUS_KEY, Locale::class.java)
            if (previous != null) {
                Locale.setDefault(previous)
            }
        }
    }

    /**
     * Supplies the current test locale to parameters.
     *
     * Supports both `String` (language tag) and `Locale` parameters so test
     * methods can either use the tag directly or work with the Locale object.
     */
    private class LocaleParameterResolver(private val languageTag: String) : ParameterResolver {
        override fun supportsParameter(parameterContext: ParameterContext, extensionContext: ExtensionContext): Boolean {
            return parameterContext.parameter == localeParameter(parameterContext)
        }

        override fun resolveParameter(parameterContext: ParameterContext, extensionContext: ExtensionContext): Any =
            when {
                String::class.java.isAssignableFrom(parameterContext.parameter.type) -> languageTag
                Locale::class.java.isAssignableFrom(parameterContext.parameter.type) -> Locale.forLanguageTag(languageTag)
                else -> throw ParameterResolutionException("Unsupported parameter type ${parameterContext.parameter.type}")
            }

        private fun localeParameter(parameterContext: ParameterContext): Parameter? {
            return localeParameterFor(parameterContext.declaringExecutable.parameters)
        }
    }

    private class ValueSourceParameterResolver(private val arguments: Map<Int, Any>) : ParameterResolver {
        override fun supportsParameter(parameterContext: ParameterContext, extensionContext: ExtensionContext): Boolean =
            arguments[parameterContext.index]?.let { value ->
                parameterTypeMatches(parameterContext.parameter.type, value.javaClass)
            } == true

        override fun resolveParameter(parameterContext: ParameterContext, extensionContext: ExtensionContext): Any =
            arguments.getValue(parameterContext.index)

        private fun parameterTypeMatches(parameterType: Class<*>, valueType: Class<*>): Boolean =
            parameterType.isAssignableFrom(valueType) || primitiveWrapperTypes[parameterType] == valueType
    }

    private companion object {
        private const val PREVIOUS_KEY = "previous-locale"

        fun localeParameterFor(parameters: Array<Parameter>): Parameter? {
            val candidates = parameters.filter {
                it.type == String::class.java || it.type == Locale::class.java
            }
            val marked = parameters.filter { it.isAnnotationPresent(LocaleParameter::class.java) }
            marked.firstOrNull { it !in candidates }?.let { parameter ->
                throw ParameterResolutionException(
                    "@LocaleParameter can only annotate String or Locale parameters; found ${parameter.type.name}."
                )
            }
            return when {
                candidates.size <= 1 -> candidates.singleOrNull()
                marked.size == 1 -> marked.single()
                else -> throw ParameterResolutionException(
                    "Multiple String or Locale parameters found. " +
                        "Annotate exactly one with @LocaleParameter."
                )
            }
        }

        private val primitiveWrapperTypes = mapOf(
            Boolean::class.javaPrimitiveType to Boolean::class.java,
            Byte::class.javaPrimitiveType to Byte::class.java,
            Char::class.javaPrimitiveType to Char::class.java,
            Double::class.javaPrimitiveType to Double::class.java,
            Float::class.javaPrimitiveType to Float::class.java,
            Int::class.javaPrimitiveType to Int::class.java,
            Long::class.javaPrimitiveType to Long::class.java,
            Short::class.javaPrimitiveType to Short::class.java
        )

        fun contextNamespace(context: ExtensionContext): ExtensionContext.Namespace =
            ExtensionContext.Namespace.create(WithLocaleExtension::class.java, context.uniqueId)
    }
}
