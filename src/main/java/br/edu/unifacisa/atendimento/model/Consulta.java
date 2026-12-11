package br.edu.unifacisa.atendimento.model;

import br.edu.unifacisa.atendimento.exception.RegraNegocioException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Consulta guarda os OBJETOS Paciente e Medico (associação), não apenas os ids.
 * RN02: paciente tem perfil paciente e médico tem perfil médico (garantido pelos tipos);
 * data e hora obrigatórias; status inicial AGENDADA.
 * RN05 e RN06: a situação só muda pelos métodos cancelar() e registrarAtendimento().
 */
public class Consulta {

    private static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private int id;
    private Paciente paciente;
    private Medico medico;
    private LocalDateTime dataHora;
    private StatusConsulta status = StatusConsulta.AGENDADA;
    private String observacoes;

    public Consulta() {
    }

    public Consulta(Paciente paciente, Medico medico, LocalDateTime dataHora) {
        setPaciente(paciente);
        setMedico(medico);
        setDataHora(dataHora);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        if (id < 0) {
            throw new IllegalArgumentException("O id não pode ser negativo.");
        }
        this.id = id;
    }

    public Paciente getPaciente() {
        return paciente;
    }

    public void setPaciente(Paciente paciente) {
        if (paciente == null) {
            throw new IllegalArgumentException("A consulta precisa de um paciente.");
        }
        this.paciente = paciente;
    }

    public Medico getMedico() {
        return medico;
    }

    public void setMedico(Medico medico) {
        if (medico == null) {
            throw new IllegalArgumentException("A consulta precisa de um médico.");
        }
        this.medico = medico;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public void setDataHora(LocalDateTime dataHora) {
        if (dataHora == null) {
            throw new IllegalArgumentException("A data e hora da consulta são obrigatórias.");
        }
        this.dataHora = dataHora;
    }

    public StatusConsulta getStatus() {
        return status;
    }

    public void setStatus(StatusConsulta status) {
        if (status == null) {
            throw new IllegalArgumentException("O status é obrigatório.");
        }
        this.status = status;
    }

    public String getObservacoes() {
        return observacoes;
    }

    public void setObservacoes(String observacoes) {
        this.observacoes = observacoes;
    }

    // ------------------------------------------------ regras de negócio

    /**
     * RN05: só uma consulta agendada pode ser cancelada.
     * Realizada e cancelada são estados finais.
     */
    public void cancelar() {
        exigirAgendada();
        this.status = StatusConsulta.CANCELADA;
    }

    /**
     * RN05 e RN06: só o médico desta consulta registra o atendimento, e as
     * observações são obrigatórias para marcar a consulta como realizada.
     */
    public void registrarAtendimento(Medico medicoQueAtendeu, String observacoes) {
        exigirAgendada();
        if (medicoQueAtendeu == null || medicoQueAtendeu.getId() != this.medico.getId()) {
            throw new RegraNegocioException(
                    "Só o médico da consulta pode registrar o atendimento.");
        }
        if (observacoes == null || observacoes.isBlank()) {
            throw new RegraNegocioException(
                    "As observações são obrigatórias para registrar o atendimento.");
        }
        this.observacoes = observacoes.trim();
        this.status = StatusConsulta.REALIZADA;
    }

    /** RN05: consultas realizadas ou canceladas não podem mais ser alteradas. */
    private void exigirAgendada() {
        if (status != StatusConsulta.AGENDADA) {
            throw new RegraNegocioException("Esta consulta já está "
                    + status.getValorBanco() + " e não pode mais ser alterada.");
        }
    }

    @Override
    public String toString() {
        return String.format("Consulta #%d | %s | %s | Paciente: %s | Médico: %s (%s)%s",
                id,
                dataHora.format(FORMATO),
                status,
                paciente.getNome(),
                medico.getNome(),
                medico.getEspecialidade() == null ? "-" : medico.getEspecialidade(),
                observacoes == null || observacoes.isBlank() ? "" : " | Obs.: " + observacoes);
    }
}
