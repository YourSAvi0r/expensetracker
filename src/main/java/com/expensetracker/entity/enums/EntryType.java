package com.expensetracker.entity.enums;

/** Income or Expense (categories.type, transactions.type, budgets.category_type).
 *  Constant names must equal the MySQL ENUM values exactly (JSON uses the same words). */
public enum EntryType { Income, Expense }
