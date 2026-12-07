package com.ittoolbox.services;

import com.ittoolbox.core.ToolOutput;

import java.util.function.Supplier;

/**
 * One safe, read-only troubleshooting check.
 *
 * @param mayNeedElevation true if Windows may require administrator rights for this check
 * @param guidance         advice shown when the check reports a problem
 */
public record DiagnosticCheck(String id, String name, String description, boolean mayNeedElevation,
                              String guidance, Supplier<ToolOutput> action) {
}
