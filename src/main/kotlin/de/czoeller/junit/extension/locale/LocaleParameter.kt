package de.czoeller.junit.extension.locale

/**
 * Identifies the parameter that receives the locale supplied by [WithLocale]
 * when a test template has multiple `String` or [java.util.Locale] parameters.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.VALUE_PARAMETER)
annotation class LocaleParameter
