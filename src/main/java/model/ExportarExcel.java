package model;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class ExportarExcel {

    /**
     * Exporta las ventas (efectivo, virtuales y mixtas) a un Excel con
     * columnas Fecha y Monto. Todas las filas llevan la fecha del día en que
     * se exporta el archivo; se conserva la hora original de cada venta.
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
            LocalDate hoy = LocalDate.now();

            int fila = 1;
            for (Venta venta : ventas) {
                Row row = hoja.createRow(fila++);

                LocalTime hora = venta.getFecha() != null
                        ? venta.getFecha().toLocalTime()
                        : LocalTime.MIDNIGHT;
                row.createCell(0).setCellValue(hoy.atTime(hora).format(formato));

                // Monto total de la venta (efectivo, virtual o mixta)
                row.createCell(1).setCellValue(venta.getTotal() != null ? venta.getTotal() : 0.0);
            }

            hoja.autoSizeColumn(0);
            hoja.autoSizeColumn(1);

            workbook.write(archivo);
        }
    }

}
