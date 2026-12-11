package br.edu.unifacisa.atendimento.service;

import br.edu.unifacisa.atendimento.dao.ConsultaDAO;
import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Consulta;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Regras de agendamento (RF06). Cada operação confere as regras ANTES de
 * chamar o DAO; se uma regra falhar, nada é gravado.
 */
public class ConsultaService {

    private final ConsultaDAO consultaDAO;

    /** Relógio usado para saber "agora". Nos testes recebe um relógio fixo. */
    private final Clock relogio;

    public ConsultaService(ConsultaDAO consultaDAO) {
        this(consultaDAO, Clock.systemDefaultZone());
    }

    public ConsultaService(ConsultaDAO consultaDAO, Clock relogio) {
        this.consultaDAO = consultaDAO;
        this.relogio = relogio;
    }

    /**
     * Agenda uma consulta.
     * RN02: os tipos Paciente e Medico garantem os perfis certos.
     * RN03: só em data e hora futuras.
     * RN04: o médico não pode ter outra consulta no mesmo horário.
     */
    public Consulta agendar(Paciente paciente, Medico medico, LocalDateTime dataHora) {
        if (paciente == null || medico == null || dataHora == null) {
            throw new RegraNegocioException("Informe o paciente, o médico e a data e hora.");
        }
        if (!dataHora.isAfter(LocalDateTime.now(relogio))) {
            throw new RegraNegocioException(
                    "A consulta deve ser agendada para uma data e hora futuras.");
        }
        if (consultaDAO.existeConsultaNoHorario(medico.getId(), dataHora)) {
            throw new RegraNegocioException("O médico já tem uma consulta neste horário.");
        }
        Consulta consulta = new Consulta(paciente, medico, dataHora); // status inicial AGENDADA
        return consultaDAO.inserir(consulta);
    }

    /** RN05: cancela uma consulta agendada. */
    public Consulta cancelar(int consultaId) {
        Consulta consulta = buscar(consultaId);
        consulta.cancelar();
        consultaDAO.atualizar(consulta);
        return consulta;
    }

    /** RN05 e RN06: o médico da consulta registra as observações e ela vira realizada. */
    public Consulta registrarAtendimento(int consultaId, Medico medico, String observacoes) {
        Consulta consulta = buscar(consultaId);
        consulta.registrarAtendimento(medico, observacoes);
        consultaDAO.atualizar(consulta);
        return consulta;
    }

    // ------------------------------------------------------------- listagens

    public List<Consulta> listarTodas() {
        return consultaDAO.listarTodos();
    }

    public List<Consulta> listarPorMedico(int medicoId) {
        return consultaDAO.listarPorMedico(medicoId);
    }

    public List<Consulta> listarPorPaciente(int pacienteId) {
        return consultaDAO.listarPorPaciente(pacienteId);
    }

    public List<Consulta> listarPorData(LocalDate data) {
        return consultaDAO.listarPorData(data);
    }

    private Consulta buscar(int consultaId) {
        return consultaDAO.buscarPorId(consultaId)
                .orElseThrow(() -> new RegraNegocioException(
                        "Consulta não encontrada: id " + consultaId + "."));
    }
}
