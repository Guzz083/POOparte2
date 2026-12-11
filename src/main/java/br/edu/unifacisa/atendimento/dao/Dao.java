package br.edu.unifacisa.atendimento.dao;

import java.util.List;
import java.util.Optional;

/**
 * Contrato genérico de acesso a dados (abstração + generics).
 * UsuarioDAO implementa Dao&lt;Usuario&gt; e ConsultaDAO implementa Dao&lt;Consulta&gt;.
 *
 * @param <T> o tipo de objeto que o DAO grava e lê
 */
public interface Dao<T> {

    /** Grava o objeto e o devolve com o id gerado pelo banco. */
    T inserir(T obj);

    void atualizar(T obj);

    void excluir(int id);

    /** Optional vazio quando não existe registro com esse id. */
    Optional<T> buscarPorId(int id);

    List<T> listarTodos();
}
