package org.rescuelink.adapter;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.rescuelink.port.CertificateGeneratorPort;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Adaptador secundario de generación de documentos PDF con OpenPDF y código QR ZXing (HU14).
 * Desacoplado del dominio mediante CertificateGeneratorPort (ISO 25010 Modularidad y Modificabilidad).
 */
@Component
public class OpenPdfCertificateAdapter implements CertificateGeneratorPort {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm 'PET'")
            .withZone(ZoneId.of("America/Lima"));

    @Override
    public byte[] generarCertificadoAdopcionPdf(CertificatePayload payload) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 42, 42);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font brandFont = new Font(Font.HELVETICA, 20, Font.BOLD, new Color(15, 23, 42));
            Font subtitleFont = new Font(Font.HELVETICA, 11, Font.NORMAL, new Color(71, 85, 105));
            Font sectionFont = new Font(Font.HELVETICA, 12, Font.BOLD, new Color(3, 105, 161));
            Font labelFont = new Font(Font.HELVETICA, 10, Font.BOLD, new Color(51, 65, 85));
            Font valueFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(15, 23, 42));
            Font hashFont = new Font(Font.COURIER, 12, Font.BOLD, new Color(21, 128, 61));
            Font legalFont = new Font(Font.HELVETICA, 8, Font.ITALIC, new Color(100, 116, 139));

            Paragraph header = new Paragraph("RESCUELINK PERU - CERTIFICADO OFICIAL DE ADOPCION", brandFont);
            header.setAlignment(Element.ALIGN_CENTER);
            document.add(header);

            Paragraph sub = new Paragraph(
                    "Emitido en cumplimiento de la Ley N° 30407 - Ley de Proteccion y Bienestar Animal",
                    subtitleFont
            );
            sub.setAlignment(Element.ALIGN_CENTER);
            sub.setSpacingAfter(18f);
            document.add(sub);

            PdfPTable badgeTable = new PdfPTable(1);
            badgeTable.setWidthPercentage(100);
            PdfPCell badgeCell = new PdfPCell(new Phrase("SELLO CRIPTOGRAFICO SHA-256: " + payload.codigoCertificadoQr(), hashFont));
            badgeCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            badgeCell.setBackgroundColor(new Color(240, 253, 244));
            badgeCell.setBorderColor(new Color(34, 197, 94));
            badgeCell.setPadding(10f);
            badgeTable.addCell(badgeCell);
            badgeTable.setSpacingAfter(16f);
            document.add(badgeTable);

            Paragraph secAnimal = new Paragraph("1. EXPEDIENTE DE LA MASCOTA ADOPTADA", sectionFont);
            secAnimal.setSpacingAfter(8f);
            document.add(secAnimal);

            PdfPTable animalTable = new PdfPTable(new float[]{35f, 65f});
            animalTable.setWidthPercentage(100);
            addRow(animalTable, "Nombre de la mascota:", payload.nombreAnimal(), labelFont, valueFont);
            addRow(animalTable, "Especie:", payload.especie(), labelFont, valueFont);
            addRow(animalTable, "Edad estimada:", payload.edadEstimada(), labelFont, valueFont);
            addRow(animalTable, "Albergue certificador:", payload.nombreAlbergue(), labelFont, valueFont);
            addRow(animalTable, "Direccion del refugio:", payload.direccionAlbergue(), labelFont, valueFont);
            animalTable.setSpacingAfter(14f);
            document.add(animalTable);

            Paragraph secAdopter = new Paragraph("2. TITULAR DE TENENCIA RESPONSABLE", sectionFont);
            secAdopter.setSpacingAfter(8f);
            document.add(secAdopter);

            PdfPTable adopterTable = new PdfPTable(new float[]{35f, 65f});
            adopterTable.setWidthPercentage(100);
            addRow(adopterTable, "Adoptante titular:", payload.nombreAdoptante(), labelFont, valueFont);
            addRow(adopterTable, "Correo verificado:", payload.emailAdoptante(), labelFont, valueFont);
            addRow(adopterTable, "Modalidad de vivienda:", payload.tipoVivienda(), labelFont, valueFont);
            addRow(adopterTable, "Fecha de adjudicacion:", DATE_FMT.format(payload.fechaEmision()), labelFont, valueFont);
            addRow(adopterTable, "ID Transaccion:", payload.solicitudId().toString(), labelFont, valueFont);
            adopterTable.setSpacingAfter(16f);
            document.add(adopterTable);

            byte[] qrPngBytes = generarImagenQr(payload.urlVerificacion(), 150, 150);
            Image qrImage = Image.getInstance(qrPngBytes);
            qrImage.setAlignment(Element.ALIGN_CENTER);
            document.add(qrImage);

            Paragraph qrCaption = new Paragraph("Escanee el codigo QR o verifique en linea: " + payload.urlVerificacion(), subtitleFont);
            qrCaption.setAlignment(Element.ALIGN_CENTER);
            qrCaption.setSpacingAfter(18f);
            document.add(qrCaption);

            Paragraph legal = new Paragraph(
                    "Declaracion Jurada: El adoptante asume la custodia legal y sanitaria del ejemplar descrito, "
                            + "comprometiendose a garantizar alimentacion adecuada, atencion medico-veterinaria periodica "
                            + "y trato libre de maltrato conforme al marco vigente de la Ley N° 30407.",
                    legalFont
            );
            legal.setAlignment(Element.ALIGN_JUSTIFIED);
            document.add(legal);

            document.close();
            return baos.toByteArray();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Error al generar el Certificado Oficial en PDF", e);
        }
    }

    private void addRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBackgroundColor(new Color(248, 250, 252));
        c1.setBorderColor(new Color(203, 213, 225));
        c1.setPadding(6f);

        PdfPCell c2 = new PdfPCell(new Phrase(value != null ? value : "N/A", valueFont));
        c2.setBorderColor(new Color(203, 213, 225));
        c2.setPadding(6f);

        table.addCell(c1);
        table.addCell(c2);
    }

    private byte[] generarImagenQr(String contenido, int ancho, int alto) {
        try (ByteArrayOutputStream pngOut = new ByteArrayOutputStream()) {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(contenido, BarcodeFormat.QR_CODE, ancho, alto);
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", pngOut);
            return pngOut.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("No fue posible codificar la matriz QR", e);
        }
    }
}
