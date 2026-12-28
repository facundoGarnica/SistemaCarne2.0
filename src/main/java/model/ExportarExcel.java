package model;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ExportarExcel {

    /**
     * Exporta las ventas (efectivo, virtuales y mixtas) a un Excel con
     * columnas Fecha y Monto. Cada fila lleva la fecha y hora reales de su
     * venta, ordenadas de la más vieja a la más nueva.
     */
    public static void exportarVentas(List<Venta> ventas, String ruta) throws IOException {

        try (Workbook workbook = new XSSFWorkbook();
             FileOutputStream archivo = new FileOutputStream(ruta)) {

            Sheet hoja = workbook.createSheet("Ventas");

            // Encabezados
            Row encabezado = hoja.createRow(0);
            encabezado.createCell(0).setCellValue("Fecha");
            encabezado.createCell(1).setCellValue("Monto");

            DateTimeFormatter formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

            List<Venta> ordenadas = new ArrayList<>(ventas);
            ordenadas.sort(Comparator.comparing(Venta::getFecha,
                    Comparator.nullsLast(Comparator.naturalOrder())));

            int fila = 1;
            for (Venta venta : ordenadas) {
                Row row = hoja.createRow(fila++);

                // Fecha y hora reales en que se hizo la venta
                row.createCell(0).setCellValue(
                        venta.getFecha() != null ? venta.getFecha().format(formato) : "");

                // Monto total de la venta (efectivo, virtual o mixta)
                row.createCell(1).setCellValue(venta.getTotal() != null ? venta.getTotal() : 0.0);
            }

            hoja.autoSizeColumn(0);
            hoja.autoSizeColumn(1);

            workbook.write(archivo);
        }
    }

}
