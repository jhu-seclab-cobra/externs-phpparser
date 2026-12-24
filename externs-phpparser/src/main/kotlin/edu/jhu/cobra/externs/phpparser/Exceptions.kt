package edu.jhu.cobra.externs.phpparser

// Design: docs/design.md#exception--error-types

/**
 * Thrown when a required executable, bundled resource or ZIP entry is not found.
 *
 * @param name the name of the missing file
 * @param under the place searched, or null for the system
 */
public class ExternalBinaryNotFoundException(
    public val name: String,
    public val under: String? = null,
) : RuntimeException("$name does not exist under ${under ?: "the system"}.")

/**
 * Thrown when an executable, or the version string it is checked against, fails validation.
 *
 * @param name the path of the executable, or the rejected version string
 * @param reason why it is invalid
 * @param cause the underlying failure, when validation failed because of another error
 */
public class ExternalBinaryInvalidException(
    public val name: String,
    public val reason: String? = null,
    cause: Throwable? = null,
) : RuntimeException("$name provided is invalid: $reason", cause)

/**
 * Exception to indicate that an expected command line argument is missing.
 * @param argName the name of the missing argument.
 */
public class ExternalBinaryArgumentMissException(
    public val argName: String,
) : RuntimeException("Argument $argName has not been initialized.")
