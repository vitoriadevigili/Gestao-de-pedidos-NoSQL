# Roteiro de testes manuais

Roteiro para validar a aplicação depois da migração para o MongoDB. Ele cobre todas as telas e as regras de negócio que, sem chaves estrangeiras, passaram a ser garantidas pelos services.

## Preparação

1. Comece com os dados base, por uma das duas opções do README:
   - Opção A (Docker): `docker compose down -v` e depois `docker compose up -d`;
   - Opção B (dump): `docker exec gestao-pedidos-mongo mongorestore --archive=/dump/gestao_pedidos.archive --drop`.
2. Inicie o backend e o frontend e acesse `http://localhost:4200`.

Para conferir o banco durante os testes, use o MongoDB Compass (`mongodb://localhost:27017/?directConnection=true`) ou o `mongosh`:

```bash
docker exec -it gestao-pedidos-mongo mongosh gestao_pedidos
```

## 1. Autenticação

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 1.1 | Entrar com `teste@gmail.com` / `Teste123` | Abre o dashboard |
| 1.2 | Entrar com senha errada | Mensagem de erro; não entra |
| 1.3 | Cadastrar uma conta nova com um e-mail que já existe | Erro "E-mail já cadastrado" |
| 1.4 | Sair (logout) e tentar voltar a uma página interna pelo endereço | Volta para o login |

## 2. Dashboard (usuário `teste@gmail.com`)

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 2.1 | Filtrar de 01/06/2026 a 30/09/2026 | Faturamento **R$ 3.430,00**, **5** pedidos, **4** clientes |
| 2.2 | Ver o gráfico de evolução no mesmo período | Jun **450**, Jul **1.100**, Ago **400**, Set **1.480** |
| 2.3 | Ver os produtos mais vendidos | 1º ESTOJO NECESSAIRE TAM P (100), 2º PESOS DE PORTA SAQUINHO GR (100) |
| 2.4 | Ver os últimos pedidos | 5 pedidos, do mais recente (25/09) ao mais antigo (05/06), com nome do cliente |
| 2.5 | Filtrar um período sem pedidos (ex.: janeiro/2025) | Cards zerados e mensagem de "nenhum pedido" |

## 3. Clientes

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 3.1 | Listar clientes | 6 clientes |
| 3.2 | Abrir o detalhe de um cliente | Dados e endereço completos |
| 3.3 | Cadastrar um cliente com endereço | Aparece na lista; no banco, o `endereco` fica dentro do documento do cliente |
| 3.4 | Editar só a cidade do endereço | Cidade alterada; o restante do endereço é mantido |
| 3.5 | Inativar um cliente | Ele não aparece mais na seleção de cliente ao criar um pedido |
| 3.6 | Excluir um cliente **sem** pedidos | Excluído |
| 3.7 | Excluir um cliente **com** pedidos (ex.: EMPORIO ASTRAL) | Bloqueado: "Cliente vinculado a um pedido não pode ser deletado" |

## 4. Produtos

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 4.1 | Listar produtos | 10 produtos |
| 4.2 | Cadastrar e editar um produto | Valores com centavos corretos (ex.: 4,20) |
| 4.3 | Inativar um produto | Ele não aparece mais na seleção de produto do pedido |
| 4.4 | Excluir um produto **sem** pedidos | Excluído |
| 4.5 | Excluir um produto **usado** em pedido (ex.: ESTOJO NECESSAIRE TAM P) | Bloqueado: "Produto vinculado a um pedido não pode ser deletado" |

## 5. Pedidos

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 5.1 | Listar pedidos | 5 pedidos, com cliente, quantidade de itens e valor total |
| 5.2 | Abrir o detalhe de um pedido | Itens com nome do produto, quantidade e valor unitário |
| 5.3 | Cadastrar um pedido com 2 produtos | Valor total = soma de quantidade × valor unitário; no banco, um único documento com o array `itens` |
| 5.4 | Tentar incluir o mesmo produto duas vezes no pedido | Erro de produto duplicado |
| 5.5 | Ao criar um pedido, abrir a seleção de cliente e de produto | Só aparecem clientes e produtos ativos (a API também recusa pedido para cliente inativo: "Cliente está inativo") |
| 5.6 | Editar um pedido: mudar a quantidade de um item e incluir outro produto | Total recalculado; os demais itens são mantidos |
| 5.7 | Excluir um pedido | Some da lista e do dashboard |

## 6. Perfil e exclusão de conta

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 6.1 | Alterar nome e e-mail no perfil | Dados atualizados |
| 6.2 | Alterar a senha informando a senha atual errada | Erro "Senha atual incorreta" |
| 6.3 | Criar uma conta nova, cadastrar 1 cliente, 1 produto e 1 pedido, e excluir a conta | Volta para o login |
| 6.4 | Conferir o banco depois do 6.3 | Nenhum documento com o `usuarioId` da conta excluída em `clientes`, `produtos` e `pedidos` |

Consulta para o 6.4 (substitua pelo id do usuário excluído):

```js
["clientes", "produtos", "pedidos"].map(c => db[c].countDocuments({ usuarioId: ObjectId("...") }))
// esperado: [ 0, 0, 0 ]
```

## 7. Isolamento entre usuários

| # | Ação | Resultado esperado |
| --- | --- | --- |
| 7.1 | Entrar com uma conta nova | Clientes, produtos, pedidos e dashboard vazios |
| 7.2 | Com a conta nova, abrir pelo endereço o detalhe de um pedido do `teste@gmail.com` (copie o id da URL) | "Pedido não encontrado" |
