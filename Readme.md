# Sistema de Gestión de Servicios de Retroexcavadora (Android v1.0)

Aplicación móvil Android pensada para administrar de forma práctica los servicios diarios de retroexcavadora, evitar el desorden de comprobantes o papeles sueltos y consolidar el cobro mensual por cliente.

## Propósito y flujo de trabajo

El sistema está enfocado en el ciclo operativo y de cobro diario/mensual:

1. **Gestión de clientes:** Registro y mantención de datos de clientes (`CLIENTE`).
2. **Reportes diarios (`REPORTE`):** Registro rápido de jornadas con horas trabajadas, valor hora, lugar, operador y cálculo diario (`totalDia`).
3. **Exportación a PDF:** Generación de PDFs automatizados tanto para cobros o respaldos diarios como para consolidados mensuales por cliente.
4. **Consolidación mensual (`ESTADO_PAGO`):** Agrupación de los trabajos realizados por un cliente en un período (mes/año) para emitir un estado de pago con horas totales, neto, IVA (19%) y total a pagar, evitando entregar decenas de comprobantes separados por cada día.
5. **Facturación, boletas y control de pagos (`FACTURA`, `BOLETA`, `PAGO`):** Registro de documentos tributarios y seguimiento de abonos o saldos pendientes.
6. **Historial y dashboard:** Consulta rápida de registros y resumen visual del estado operativo.

## Alcance de la v1.0 y mejoras futuras

* **Incluido en v1.0:** Gestión de clientes, reportes diarios, consulta de historial, estados de pago mensuales, exportación a PDF, registro de facturas/boletas, control de pagos y dashboard.
* **Mejoras futuras (v1.1+):** Reporte mensual general de ganancias reales cruzando ingresos cobrados frente a gastos operativos del negocio (combustible, mantenciones, repuestos, operador, etc.).

## Diagramas del sistema

Los diagramas técnicos y sus archivos editables de draw.io se encuentran en `docs/diagramas/`:

* **Casos de uso (UML):**
  ![Diagrama de Casos de Uso](docs/diagramas/uml_casos_uso.png)

* **Modelo Entidad-Relación (Pata de gallo):**
  ![Modelo Entidad-Relación](docs/diagramas/modelo_er.png)

* **Arquitectura de Aplicación Android :**
  ![Arquitectura Android](docs/diagramas/arquitectura_android.png)

## Mockups

Vista general de las pantallas propuestas para la **v1.0**:

![Mockups Gestión Retroexcavadora v1.0](docs/mockups/mockups_v1.png)


## Factura y Boleta que genera la App.

Esta aplicación genera de manera automatizada una Factura o Boleta, 
con los datos del cliente, el odometro que registra la maquina, además
de el servicio realizado las horas trabajadas, etc. 

* ** Diseño de la Factura (Muestra):**
  ![Factura](docs/recibos/Factura.png)

* ** Diseño de la Boleta (Muestra):**
  ![Boleta](docs/recibos/boleta.png)

Sistema y diseño habiertos a cambios
## Autoría
Desarrollado por Cristopher Sandoval (2026). Todos los derechos reservados, salvo indicación expresa en `LICENSE`.