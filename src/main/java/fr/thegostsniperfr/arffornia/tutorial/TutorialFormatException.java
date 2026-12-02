package fr.thegostsniperfr.arffornia.tutorial;

/** A tutorial file that fails the schema; the message names the field. */
public final class TutorialFormatException extends Exception {
    public TutorialFormatException(String message) {
        super(message);
    }
}
