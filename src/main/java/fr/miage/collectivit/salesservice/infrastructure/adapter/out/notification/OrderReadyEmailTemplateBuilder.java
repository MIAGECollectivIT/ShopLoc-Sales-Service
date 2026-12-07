package fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification;

import fr.miage.collectivit.salesservice.infrastructure.adapter.in.event.OrderReadyForPickupEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderItemResponse;
import java.util.List;

/** Pure HTML template builder for Click & Collect pickup readiness customer notifications (SRP). */
public final class OrderReadyEmailTemplateBuilder {

  private OrderReadyEmailTemplateBuilder() {}

  public static String buildSubject(OrderReadyForPickupEvent event, String storeLabel) {
    String prefix =
        event.deadlineUpdated()
            ? "[ShopLoc] Nouveau délai de retrait chez "
            : "[ShopLoc] Votre commande est prête chez ";
    return prefix + storeLabel + " (" + event.orderReference() + ")";
  }

  public static String buildHtmlBody(
      OrderReadyForPickupEvent event,
      String storeLabel,
      String storeAddress,
      String formattedDeadline,
      boolean hasQr) {
    String escapedStore = escapeHtml(storeLabel);
    String escapedRef = escapeHtml(event.orderReference());
    String rawCode =
        (event.clientCode() == null || event.clientCode().isBlank())
            ? event.orderReference()
            : event.clientCode();
    String escapedCode = escapeHtml(rawCode);

    String intro = buildIntroHtml(escapedStore, escapedRef, event.deadlineUpdated());
    String addressHtml = buildAddressHtml(storeAddress);
    String itemsHtml = buildItemsListHtml(event.items());
    String qrBlock = buildQrHtml(escapedCode, hasQr);

    return """
        <!DOCTYPE html>
        <html lang="fr">
        <head><meta charset="utf-8"></head>
        <body style="font-family: 'Segoe UI', Arial, sans-serif; color: #1e293b; background-color: #f8fafc; padding: 20px;">
          <div style="max-width: 600px; margin: 0 auto; background: #ffffff; border-radius: 10px; border: 1px solid #e2e8f0; padding: 24px;">
            <div style="text-align: center; border-bottom: 2px solid #10b981; padding-bottom: 14px; margin-bottom: 18px;">
              <h1 style="color: #0f172a; margin: 0; font-size: 22px;">ShopLoc Click &amp; Collect</h1>
              <p style="color: #059669; font-weight: 600; margin: 4px 0 0 0; font-size: 13px;">Disponibilité de votre commande en boutique</p>
            </div>
            <p>Bonjour,</p>
            <p>%s</p>
            <div style="background-color: #ecfdf5; border: 1px solid #6ee7b7; border-left: 4px solid #10b981; border-radius: 6px; padding: 14px; margin: 16px 0;">
              <p style="margin: 0; font-size: 12px; text-transform: uppercase; color: #065f46; font-weight: bold;">Date et heure limite de retrait</p>
              <p style="margin: 4px 0 0 0; font-size: 16px; font-weight: bold; color: #064e3b;">Avant le %s</p>
              %s
            </div>
            <div style="background-color: #f8fafc; border: 1px solid #e2e8f0; border-radius: 6px; padding: 14px; margin-bottom: 16px;">
              <p style="margin: 0; font-size: 13px; font-weight: bold; color: #0f172a;">Articles préparés chez %s :</p>
              %s
            </div>
            %s
            <p style="font-size: 13px; color: #475569;">Présentez votre QR Code fidélité ou votre bon de retrait ci-joint lors de votre passage en boutique.</p>
            <div style="font-size: 11px; color: #94a3b8; text-align: center; margin-top: 24px; border-top: 1px solid #f1f5f9; padding-top: 12px;">
              Cet email automatique a été généré par la plateforme ShopLoc Collectiv'IT.
            </div>
          </div>
        </body>
        </html>
        """
        .formatted(
            intro, escapeHtml(formattedDeadline), addressHtml, escapedStore, itemsHtml, qrBlock);
  }

  private static String buildIntroHtml(
      String escapedStore, String escapedRef, boolean deadlineUpdated) {
    if (deadlineUpdated) {
      return "Le commerçant <strong>"
          + escapedStore
          + "</strong> a mis à jour la date limite de retrait de votre commande <strong>"
          + escapedRef
          + "</strong>.";
    }
    return "Bonne nouvelle ! Votre commande Click &amp; Collect <strong>"
        + escapedRef
        + "</strong> est prête à être retirée chez <strong>"
        + escapedStore
        + "</strong>.";
  }

  private static String buildAddressHtml(String storeAddress) {
    if (storeAddress == null || storeAddress.isBlank()) {
      return "";
    }
    return "<p style=\"margin: 6px 0 0 0; font-size: 13px; color: #334155;\"><strong>Adresse de retrait :</strong> "
        + escapeHtml(storeAddress)
        + "</p>";
  }

  private static String buildItemsListHtml(List<OrderItemResponse> items) {
    if (items == null || items.isEmpty()) {
      return "";
    }
    StringBuilder sb = new StringBuilder(256);
    sb.append("<ul style=\"margin: 8px 0 0 0; padding-left: 18px; font-size: 13px;\">");
    for (OrderItemResponse item : items) {
      sb.append("<li style=\"margin-bottom: 4px;\"><strong>")
          .append(item.quantity())
          .append("&times;</strong> ")
          .append(escapeHtml(item.productName()))
          .append("</li>");
    }
    sb.append("</ul>");
    return sb.toString();
  }

  private static String buildQrHtml(String escapedCode, boolean hasQr) {
    if (!hasQr) {
      return "";
    }
    return "<div style=\"text-align: center; margin: 18px 0;\">"
        + "<img src=\"cid:pickupQrCode\" alt=\"QR Code Retrait\" width=\"140\" height=\"140\" style=\"border: 1px solid #e2e8f0; border-radius: 8px; padding: 6px;\" />"
        + "<p style=\"margin: 6px 0 0 0; font-family: monospace; font-weight: bold; font-size: 14px; color: #0f172a;\">"
        + escapedCode
        + "</p></div>";
  }

  private static String escapeHtml(String text) {
    if (text == null) {
      return "";
    }
    return text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }
}
