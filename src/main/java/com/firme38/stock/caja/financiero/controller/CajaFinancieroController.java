package com.firme38.stock.caja.financiero.controller;

import com.firme38.stock.caja.financiero.dto.CajaFinancieroDtos.*;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroRequests.*;
import com.firme38.stock.caja.financiero.service.CajaFinancieroService;
import com.firme38.stock.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Endpoints de la infraestructura financiera 10.2.
 * Las escrituras delegan en procedimientos almacenados con EXECUTE AS OWNER.
 * El usuario operador se toma del JWT, nunca del cuerpo.
 */
@RestController
@RequestMapping("/api/caja/financiero")
public class CajaFinancieroController {

    private static final String ADMIN = "hasRole('ADMINISTRADOR')";
    private static final String ADMIN_VENDEDOR = "hasAnyRole('ADMINISTRADOR','VENDEDOR')";

    private final CajaFinancieroService service;

    public CajaFinancieroController(CajaFinancieroService service) {
        this.service = service;
    }

    /* ------------------------------------------------------------------ */
    /* Catalogos                                                           */
    /* ------------------------------------------------------------------ */

    @GetMapping("/cajas")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<CajaDTO> listarCajas() {
        return service.listarCajas();
    }

    @PostMapping("/cajas")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> crearCaja(
            @Valid @RequestBody CrearCajaRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.crearCaja(request, user.getId()));
    }

    @GetMapping("/cuentas")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<CuentaFinancieraDTO> listarCuentas(@RequestParam(required = false) String tipo) {
        return service.listarCuentas(tipo);
    }

    @PostMapping("/cuentas")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> crearCuenta(
            @Valid @RequestBody CrearCuentaFinancieraRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.crearCuentaFinanciera(request, user.getId()));
    }

    @GetMapping("/medios-pago")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<MedioPagoDTO> listarMediosPago() {
        return service.listarMediosPago();
    }

    @GetMapping("/categorias-gasto")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<CategoriaGastoDTO> listarCategoriasGasto() {
        return service.listarCategoriasGasto();
    }

    /* ------------------------------------------------------------------ */
    /* Sesiones de caja                                                    */
    /* ------------------------------------------------------------------ */

    @PostMapping("/sesiones")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> abrirSesion(
            @Valid @RequestBody AbrirSesionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.abrirSesion(request, user.getId()));
    }

    @GetMapping("/sesiones")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<SesionCajaDTO> listarSesiones(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer idCaja) {
        return service.listarSesiones(estado, idCaja);
    }

    @GetMapping("/sesiones/{id}")
    @PreAuthorize(ADMIN_VENDEDOR)
    public SesionCajaDTO obtenerSesion(@PathVariable Integer id) {
        return service.obtenerSesion(id);
    }

    @GetMapping("/sesiones/historial")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<HistorialSesionDTO> historialSesiones(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer idCaja,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return service.historialSesiones(estado, idCaja, desde, hasta);
    }

    @GetMapping("/sesiones/{id}/resumen")
    @PreAuthorize(ADMIN_VENDEDOR)
    public SesionResumenDTO resumenSesion(@PathVariable Integer id) {
        return service.sesionResumen(id);
    }

    @GetMapping("/sesiones/{id}/detalle")
    @PreAuthorize(ADMIN_VENDEDOR)
    public SesionDetalleDTO detalleSesion(@PathVariable Integer id) {
        return service.sesionDetalle(id);
    }

    @PostMapping("/sesiones/{id}/cerrar")
    @PreAuthorize(ADMIN_VENDEDOR)
    public CierreSesionResponse cerrarSesion(
            @PathVariable Integer id,
            @Valid @RequestBody CerrarSesionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return service.cerrarSesion(id, request, user.getId());
    }

    /* ------------------------------------------------------------------ */
    /* Movimientos, retiros, gastos y arqueos                              */
    /* ------------------------------------------------------------------ */

    @GetMapping("/movimientos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<MovimientoFinancieroDTO> listarMovimientos(
            @RequestParam(required = false) Integer idSesionCaja,
            @RequestParam(required = false) Integer idCuentaFinanciera,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String origen,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer idCaja,
            @RequestParam(required = false) Integer idUsuario) {
        return service.listarMovimientos(idSesionCaja, idCuentaFinanciera, tipo, estado, origen,
                desde, hasta, idCaja, idUsuario);
    }

    @PostMapping("/movimientos")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> registrarMovimiento(
            @Valid @RequestBody MovimientoManualRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarMovimiento(request, user.getId()));
    }

    @PostMapping("/retiros")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> registrarRetiro(
            @Valid @RequestBody RetiroRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarRetiro(request, user.getId()));
    }

    @GetMapping("/gastos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<GastoDTO> listarGastos(@RequestParam(required = false) Integer idSesionCaja) {
        return service.listarGastos(idSesionCaja);
    }

    @PostMapping("/gastos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> registrarGasto(
            @Valid @RequestBody GastoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarGasto(request, user.getId()));
    }

    @GetMapping("/arqueos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<ArqueoDTO> listarArqueos(@RequestParam(required = false) Integer idSesionCaja) {
        return service.listarArqueos(idSesionCaja);
    }

    @PostMapping("/arqueos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> registrarArqueo(
            @Valid @RequestBody ArqueoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarArqueo(request, user.getId()));
    }

    /* ------------------------------------------------------------------ */
    /* Cobros de venta y pagos de compra                                   */
    /* ------------------------------------------------------------------ */

    @PostMapping("/pagos-venta")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> registrarPagoVenta(
            @Valid @RequestBody PagoVentaRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarPagoVenta(request, user.getId()));
    }

    @GetMapping("/ventas/{idVenta}/pagos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<PagoVentaDTO> listarPagosVenta(@PathVariable Integer idVenta) {
        return service.listarPagosVenta(idVenta);
    }

    @GetMapping("/ventas/{idVenta}/pendiente")
    @PreAuthorize(ADMIN_VENDEDOR)
    public PendienteVentaDTO pendienteVenta(@PathVariable Integer idVenta) {
        return service.pendienteVenta(idVenta);
    }

    @PostMapping("/pagos-compra")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> registrarPagoCompra(
            @Valid @RequestBody PagoCompraRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarPagoCompra(request, user.getId()));
    }

    @PostMapping("/compras/{idCompra}/anular-con-reversion")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> anularCompraConReversion(
            @PathVariable Integer idCompra,
            @Valid @RequestBody AnularCompraConReversionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.anularCompraConReversion(idCompra, request, user.getId()));
    }

    @GetMapping("/compras/{idCompra}/pagos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<PagoCompraDTO> listarPagosCompra(@PathVariable Integer idCompra) {
        return service.listarPagosCompra(idCompra);
    }

    @GetMapping("/compras/{idCompra}/pendiente")
    @PreAuthorize(ADMIN_VENDEDOR)
    public PendienteCompraDTO pendienteCompra(@PathVariable Integer idCompra) {
        return service.pendienteCompra(idCompra);
    }

    /* ------------------------------------------------------------------ */
    /* Traspasos entre cajas                                               */
    /* ------------------------------------------------------------------ */

    @GetMapping("/traspasos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<TraspasoDTO> listarTraspasos(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer idSesion) {
        return service.listarTraspasos(estado, idSesion);
    }

    @PostMapping("/traspasos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> registrarTraspaso(
            @Valid @RequestBody TraspasoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarTraspaso(request, user.getId()));
    }

    @PostMapping("/traspasos/{id}/confirmar")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> confirmarTraspaso(
            @PathVariable Integer id,
            @Valid @RequestBody ConfirmarTraspasoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.confirmarTraspaso(id, request, user.getId()));
    }

    @PostMapping("/traspasos/{id}/rechazar")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> rechazarTraspaso(
            @PathVariable Integer id,
            @Valid @RequestBody RechazarTraspasoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.rechazarTraspaso(id, request, user.getId()));
    }

    @PostMapping("/traspasos/{id}/reversar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> reversarTraspaso(
            @PathVariable Integer id,
            @Valid @RequestBody ReversarTraspasoRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.reversarTraspaso(id, request, user.getId()));
    }

    /* ------------------------------------------------------------------ */
    /* Reversiones y cuenta corriente de clientes                          */
    /* ------------------------------------------------------------------ */

    @PostMapping("/movimientos/{id}/reversar")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> reversarMovimiento(
            @PathVariable Long id,
            @Valid @RequestBody ReversionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.reversarMovimiento(id, request, user.getId()));
    }

    @PostMapping("/ventas/{idVenta}/anular-con-reversion")
    @PreAuthorize(ADMIN)
    public ResponseEntity<OperacionResponse> anularVentaConReversion(
            @PathVariable Integer idVenta,
            @Valid @RequestBody AnularVentaConReversionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.anularVentaConReversion(idVenta, request, user.getId()));
    }

    @GetMapping("/cuentas-clientes/{idCliente}")
    @PreAuthorize(ADMIN_VENDEDOR)
    public CuentaClienteDTO obtenerCuentaCliente(@PathVariable Integer idCliente) {
        return service.obtenerCuentaCliente(idCliente);
    }

    @PostMapping("/cuentas-clientes/movimientos")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResponseEntity<OperacionResponse> registrarMovimientoCuentaCliente(
            @Valid @RequestBody MovimientoCuentaClienteRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(service.registrarMovimientoCuentaCliente(request, user.getId()));
    }

    /* ------------------------------------------------------------------ */
    /* Resumen y liquidaciones de tarjeta (solo lectura)                   */
    /* ------------------------------------------------------------------ */

    @GetMapping("/resumen")
    @PreAuthorize(ADMIN_VENDEDOR)
    public ResumenFinancieroDTO resumen() {
        return service.resumen();
    }

    @GetMapping("/liquidaciones-tarjeta")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<LiquidacionTarjetaDTO> listarLiquidacionesTarjeta(
            @RequestParam(required = false) String estado) {
        return service.listarLiquidacionesTarjeta(estado);
    }

    /* ------------------------------------------------------------------ */
    /* Operativa 10.3: balance y ventas a cobrar                           */
    /* ------------------------------------------------------------------ */

    @GetMapping("/balance")
    @PreAuthorize(ADMIN_VENDEDOR)
    public BalanceDTO balance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return service.balance(desde, hasta);
    }

    @GetMapping("/ventas-cobro")
    @PreAuthorize(ADMIN_VENDEDOR)
    public List<VentaCobroDTO> listarVentasCobro(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer idCliente,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "true") boolean soloPendientes) {
        return service.listarVentasCobro(estado, idCliente, desde, hasta, soloPendientes);
    }
}
