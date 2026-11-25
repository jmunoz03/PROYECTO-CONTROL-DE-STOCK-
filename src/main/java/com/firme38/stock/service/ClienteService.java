package com.firme38.stock.service;

import com.firme38.stock.dto.response.ClienteResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ClienteService {

    private final JdbcTemplate jdbcTemplate;

    public ClienteService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<ClienteResponse> listar() {
        String sql = """
                SELECT IdCliente, Nombre, Apellido, DNI
                FROM dbo.Cliente
                ORDER BY Apellido, Nombre, IdCliente
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> new ClienteResponse(
                rs.getInt("IdCliente"),
                rs.getString("Nombre"),
                rs.getString("Apellido"),
                rs.getString("DNI")
        ));
    }
}