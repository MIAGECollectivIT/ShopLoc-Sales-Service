package fr.miage.collectivit.salesservice.domain.exception;

public class OrderNotFoundException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public OrderNotFoundException(String message) {
    super(message);
  }
}
