package com.semiheren.lorecaravan.account.internal.validation;

/** A form that carries a password and its confirmation. */
public interface PasswordConfirmable {

    String password();

    String passwordConfirm();
}
