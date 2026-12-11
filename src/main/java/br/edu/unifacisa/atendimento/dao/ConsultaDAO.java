package br.edu.unifacisa.atendimento.dao;

import br.edu.unifacisa.atendimento.db.ConexaoBD;
import br.edu.unifacisa.atendimento.exception.PersistenciaException;
import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Consulta;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.StatusConsulta;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Acesso à tabela consultas (RF06 e RF07).
 * Cada consulta é montada com os objetos Paciente e Medico completos,
 * lidos com JOIN na tabela usuarios (associação).
 */
public class ConsultaDAO implements Dao<Consulta> {

    /**
     * SELECT base: junta usuarios duas vezes, "p" para o paciente e "m" para o médico,
     * trazendo as colunas necessárias para criar os dois objetos.
     */
    private static final String SELECT_COM_JOIN =
            "SELECT c.id, c.data_hora, c.status, c.observacoes, "
            + "p.id AS p_id, p.nome AS p_nome, p.email AS p_email, p.senha AS p_senha, "
            + "p.cpf AS p_cpf, p.telefone AS p_telefone, "
            + "m.id AS m_id, m.nome AS m_nome, m.email AS m_email, m.senha AS m_senha, "
            + "m.crm AS m_crm, m.especialidade AS m_especialidade "
            + "FROM consultas c "
            + "JOIN usuarios p ON p.id = c.paciente_id "
            + "JOIN usuarios m ON m.id = c.medico_id ";

    private static final String SQL_INSERIR =
            "INSERT INTO consultas (paciente_id, medico_id, data_hora, status, observacoes) "
            + "VALUES (?, ?, ?, ?, ?)";

    private static final String SQL_ATUALIZAR =
            "UPDATE consultas SET paciente_id = ?, medico_id = ?, data_hora = ?, status = ?, "
            + "observacoes = ? WHERE id = ?";

    private static final String SQL_EXCLUIR = "DELETE FROM consultas WHERE id = ?";

    private static final String SQL_EXISTE_NO_HORARIO =
            "SELECT 1 FROM consultas WHERE medico_id = ? AND data_hora = ?";

    // ------------------------------------------------------------------ CRUD

    @Override
    public Consulta inserir(Consulta consulta) {
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_INSERIR, Statement.RETURN_GENERATED_KEYS)) {
            preencherCampos(ps, consulta);
            ps.executeUpdate();
            try (ResultSet chaves = ps.getGeneratedKeys()) {
                if (chaves.next()) {
                    consulta.setId(chaves.getInt(1));
                }
            }
            return consulta;
        } catch (SQLIntegrityConstraintViolationException e) {
            // RN04, segunda barreira: o UNIQUE (medico_id, data_hora) do banco
            throw new RegraNegocioException("O médico já tem uma consulta neste horário.");
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível agendar a consulta.", e);
        }
    }

    @Override
    public void atualizar(Consulta consulta) {
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_ATUALIZAR)) {
            preencherCampos(ps, consulta);
            ps.setInt(6, consulta.getId());
            if (ps.executeUpdate() == 0) {
                throw new RegraNegocioException("Consulta não encontrada: id " + consulta.getId() + ".");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new RegraNegocioException("O médico já tem uma consulta neste horário.");
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível atualizar a consulta.", e);
        }
    }

    @Override
    public void excluir(int id) {
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_EXCLUIR)) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) {
                throw new RegraNegocioException("Consulta não encontrada: id " + id + ".");
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível excluir a consulta.", e);
        }
    }

    @Override
    public Optional<Consulta> buscarPorId(int id) {
        return consultar(SELECT_COM_JOIN + "WHERE c.id = ?", ps -> ps.setInt(1, id))
                .stream().findFirst();
    }

    @Override
    public List<Consulta> listarTodos() {
        return consultar(SELECT_COM_JOIN + "ORDER BY c.data_hora", ps -> { });
    }

    // ------------------------------------------------------- buscas do RF07

    public List<Consulta> listarPorMedico(int medicoId) {
        return consultar(SELECT_COM_JOIN + "WHERE c.medico_id = ? ORDER BY c.data_hora",
                ps -> ps.setInt(1, medicoId));
    }

    public List<Consulta> listarPorPaciente(int pacienteId) {
        return consultar(SELECT_COM_JOIN + "WHERE c.paciente_id = ? ORDER BY c.data_hora",
                ps -> ps.setInt(1, pacienteId));
    }

    /** Todas as consultas de um dia: de 00:00 do dia até antes de 00:00 do dia seguinte. */
    public List<Consulta> listarPorData(LocalDate data) {
        return consultar(SELECT_COM_JOIN + "WHERE c.data_hora >= ? AND c.data_hora < ? ORDER BY c.data_hora",
                ps -> {
                    ps.setObject(1, data.atStartOfDay());
                    ps.setObject(2, data.plusDays(1).atStartOfDay());
                });
    }

    /**
     * RN04: o médico já tem consulta neste horário? Conta todas as situações,
     * porque o UNIQUE (medico_id, data_hora) do banco também conta.
     */
    public boolean existeConsultaNoHorario(int medicoId, LocalDateTime dataHora) {
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(SQL_EXISTE_NO_HORARIO)) {
            ps.setInt(1, medicoId);
            ps.setObject(2, dataHora);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível consultar a agenda do médico.", e);
        }
    }

    // ----------------------------------------------- mapeamento objeto-relacional

    /** Monta a consulta com os objetos Paciente e Medico vindos do JOIN. */
    private Consulta montarConsulta(ResultSet rs) throws SQLException {
        Paciente paciente = new Paciente(rs.getInt("p_id"), rs.getString("p_nome"),
                rs.getString("p_email"), rs.getString("p_senha"),
                rs.getString("p_cpf"), rs.getString("p_telefone"));

        Medico medico = new Medico(rs.getInt("m_id"), rs.getString("m_nome"),
                rs.getString("m_email"), rs.getString("m_senha"),
                rs.getString("m_crm"), rs.getString("m_especialidade"));

        Consulta consulta = new Consulta(paciente, medico,
                rs.getObject("data_hora", LocalDateTime.class));
        consulta.setId(rs.getInt("id"));
        consulta.setStatus(StatusConsulta.deValorBanco(rs.getString("status")));
        consulta.setObservacoes(rs.getString("observacoes"));
        return consulta;
    }

    /** Preenche os 5 primeiros "?" de INSERT e UPDATE. */
    private void preencherCampos(PreparedStatement ps, Consulta consulta) throws SQLException {
        ps.setInt(1, consulta.getPaciente().getId());
        ps.setInt(2, consulta.getMedico().getId());
        ps.setObject(3, consulta.getDataHora());
        ps.setString(4, consulta.getStatus().getValorBanco());
        ps.setString(5, consulta.getObservacoes());
    }

    private List<Consulta> consultar(String sql, UsuarioDAO.Parametros parametros) {
        List<Consulta> consultas = new ArrayList<>();
        try (Connection conexao = ConexaoBD.getConnection();
             PreparedStatement ps = conexao.prepareStatement(sql)) {
            parametros.preencher(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    consultas.add(montarConsulta(rs));
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Não foi possível listar as consultas.", e);
        }
        return consultas;
    }
}
