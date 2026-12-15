package it.unicas.se.affittalo.gui;

import java.util.EnumMap;
import java.util.Map;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException.Field;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.RegistrationRequest;
import it.unicas.se.affittalo.service.UserRegistrationService;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

public class RegistrationController {

    static final String REGISTRATION_FAILED = "Impossibile completare la registrazione, riprova più tardi";
    static final String REGISTRATION_COMPLETED = "Registrazione completata";

    @FXML
    private TextField firstNameField;

    @FXML
    private TextField lastNameField;

    @FXML
    private TextField emailField;

    @FXML
    private ComboBox<City> cityBox;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label firstNameError;

    @FXML
    private Label lastNameError;

    @FXML
    private Label emailError;

    @FXML
    private Label cityError;

    @FXML
    private Label passwordError;

    @FXML
    private Label formError;

    private final UserRegistrationService registration;
    private final AuthService auth;
    private final CatalogService catalog;
    private final Navigator navigator;

    private final Map<Field, Control> fields = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    public RegistrationController(UserRegistrationService registration, AuthService auth,
                                  CatalogService catalog, Navigator navigator) {
        this.registration = registration;
        this.auth = auth;
        this.catalog = catalog;
        this.navigator = navigator;
    }

    @FXML
    private void initialize() {
        fields.put(Field.FIRST_NAME, firstNameField);
        fields.put(Field.LAST_NAME, lastNameField);
        fields.put(Field.EMAIL, emailField);
        fields.put(Field.CITY, cityBox);
        fields.put(Field.PASSWORD, passwordField);

        fieldErrors.put(Field.FIRST_NAME, firstNameError);
        fieldErrors.put(Field.LAST_NAME, lastNameError);
        fieldErrors.put(Field.EMAIL, emailError);
        fieldErrors.put(Field.CITY, cityError);
        fieldErrors.put(Field.PASSWORD, passwordError);

        try {
            cityBox.getItems().setAll(catalog.cities());
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    @FXML
    private void onRegister() {
        clearErrors();

        User user;
        try {
            user = registration.register(new RegistrationRequest(
                    firstNameField.getText(),
                    lastNameField.getText(),
                    emailField.getText(),
                    passwordField.getText(),
                    cityBox.getValue()));
        } catch (InvalidRegistrationDataException invalid) {
            showFieldError(invalid.getField(), invalid.getMessage());
            return;
        } catch (EmailAlreadyRegisteredException taken) {
            showFieldError(Field.EMAIL, taken.getMessage());
            return;
        } catch (RegistrationException other) {
            Forms.showError(formError, other.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, REGISTRATION_FAILED);
            return;
        }

        auth.signIn(user);
        Forms.inform(emailField.getScene().getWindow(), REGISTRATION_COMPLETED,
                "Benvenuto su Affittalo, " + user.getFirstName() + "!");
        navigator.showMain();
    }

    @FXML
    private void onBackToLogin() {
        navigator.showLogin();
    }

    private void showFieldError(Field field, String message) {
        if (field == null) {
            Forms.showError(formError, message);
            return;
        }
        Forms.markInvalid(fields.get(field));
        Forms.showError(fieldErrors.get(field), message);
    }

    private void clearErrors() {
        Forms.clearInvalid(fields.values());
        for (Label fieldError : fieldErrors.values()) {
            Forms.hideError(fieldError);
        }
        Forms.hideError(formError);
    }
}
