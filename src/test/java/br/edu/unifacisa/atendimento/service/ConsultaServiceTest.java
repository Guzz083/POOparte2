package br.edu.unifacisa.atendimento.service;

import br.edu.unifacisa.atendimento.dao.ConsultaDAO;
import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Consulta;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.StatusConsulta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RN03 a RN06 aplicadas pelo ConsultaService. Usa um DAO falso em memória e
 * um relógio fixo em 10/12/2026 10:00, para não depender do banco nem do dia.
 */
class ConsultaServiceTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 10, 10, 0);

    private DaoEmMemoria dao;
    private ConsultaService service;
    private Paciente paciente;
    private Medico medico;
    private Medico outroMedico;

    @BeforeEach
    void preparar() {
        dao = new DaoEmMemoria();
        Clock relogio = Clock.fixed(AGORA.atZone(FUSO).toInstant(), FUSO);
        service = new ConsultaService(dao, relogio);
        paciente = new Paciente(1, "Paciente Teste", "paciente@teste.com", "123456", null, null);
        medico = new Medico(2, "Médico Teste", "medico@teste.com", "123456", "CRM-1", null);
        outroMedico = new Medico(3, "Outro Médico", "outro@teste.com", "123456", "CRM-2", null);
    }

    // ---------------------------------------------------------------- RN03

    @Test
    @DisplayName("RN03: agendar no futuro grava a consulta como agendada")
    void agendarNoFuturo() {
        Consulta consulta = service.agendar(paciente, medico, AGORA.plusDays(1));
        assertEquals(1, dao.consultas.size());
        assertTrue(consulta.getId() > 0);
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
    }

    @Test
    @DisplayName("RN03: agendar no passado é recusado e nada é gravado")
    void agendarNoPassado() {
        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> service.agendar(paciente, medico, AGORA.minusHours(1)));
        assertEquals("A consulta deve ser agendada para uma data e hora futuras.", erro.getMessage());
        assertTrue(dao.consultas.isEmpty());
    }

    @Test
    @DisplayName("RN03: agendar exatamente para agora também é recusado")
    void agendarParaAgora() {
        assertThrows(RegraNegocioException.class, () -> service.agendar(paciente, medico, AGORA));
        assertTrue(dao.consultas.isEmpty());
    }

    // ---------------------------------------------------------------- RN04

    @Test
    @DisplayName("RN04: o mesmo médico não pode ter duas consultas no mesmo horário")
    void medicoComHorarioOcupado() {
        LocalDateTime horario = AGORA.plusDays(2);
        service.agendar(paciente, medico, horario);
        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> service.agendar(paciente, medico, horario));
        assertEquals("O médico já tem uma consulta neste horário.", erro.getMessage());
        assertEquals(1, dao.consultas.size());
    }

    @Test
    @DisplayName("RN04: outro médico pode atender no mesmo horário")
    void outroMedicoMesmoHorario() {
        LocalDateTime horario = AGORA.plusDays(2);
        service.agendar(paciente, medico, horario);
        service.agendar(paciente, outroMedico, horario);
        assertEquals(2, dao.consultas.size());
    }

    // ------------------------------------------------------------ RN05 e RN06

    @Test
    @DisplayName("RN05: cancelar pelo service grava a nova situação")
    void cancelarGravaSituacao() {
        Consulta consulta = service.agendar(paciente, medico, AGORA.plusDays(1));
        service.cancelar(consulta.getId());
        assertEquals(StatusConsulta.CANCELADA, dao.buscarPorId(consulta.getId()).orElseThrow().getStatus());
        assertEquals(1, dao.atualizacoes);
    }

    @Test
    @DisplayName("RN05: consulta cancelada não pode ser alterada e nada é gravado")
    void naoAlteraConsultaCancelada() {
        Consulta consulta = service.agendar(paciente, medico, AGORA.plusDays(1));
        service.cancelar(consulta.getId());
        assertThrows(RegraNegocioException.class, () -> service.cancelar(consulta.getId()));
        assertThrows(RegraNegocioException.class,
                () -> service.registrarAtendimento(consulta.getId(), medico, "Observação"));
        assertEquals(1, dao.atualizacoes);
    }

    @Test
    @DisplayName("RN06: o médico da consulta registra o atendimento pelo service")
    void registrarAtendimento() {
        Consulta consulta = service.agendar(paciente, medico, AGORA.plusDays(1));
        service.registrarAtendimento(consulta.getId(), medico, "Exames normais.");
        Consulta gravada = dao.buscarPorId(consulta.getId()).orElseThrow();
        assertEquals(StatusConsulta.REALIZADA, gravada.getStatus());
        assertEquals("Exames normais.", gravada.getObservacoes());
    }

    @Test
    @DisplayName("RN06: outro médico é recusado e nada é gravado")
    void outroMedicoNaoRegistra() {
        Consulta consulta = service.agendar(paciente, medico, AGORA.plusDays(1));
        assertThrows(RegraNegocioException.class,
                () -> service.registrarAtendimento(consulta.getId(), outroMedico, "Observação"));
        assertEquals(0, dao.atualizacoes);
    }

    @Test
    @DisplayName("Consulta inexistente gera mensagem clara")
    void consultaInexistente() {
        RegraNegocioException erro = assertThrows(RegraNegocioException.class, () -> service.cancelar(999));
        assertEquals("Consulta não encontrada: id 999.", erro.getMessage());
    }

    /** DAO falso: guarda as consultas numa lista, sem banco de dados. */
    private static class DaoEmMemoria extends ConsultaDAO {
        final List<Consulta> consultas = new ArrayList<>();
        int atualizacoes = 0;
        private int proximoId = 1;

        @Override
        public Consulta inserir(Consulta consulta) {
            consulta.setId(proximoId++);
            consultas.add(consulta);
            return consulta;
        }

        @Override
        public void atualizar(Consulta consulta) {
            atualizacoes++;
        }

        @Override
        public Optional<Consulta> buscarPorId(int id) {
            return consultas.stream().filter(c -> c.getId() == id).findFirst();
        }

        @Override
        public boolean existeConsultaNoHorario(int medicoId, LocalDateTime dataHora) {
            return consultas.stream().anyMatch(c ->
                    c.getMedico().getId() == medicoId && c.getDataHora().equals(dataHora));
        }
    }
}
