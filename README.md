# Gestão de Pedidos

Sistema de gestão de pedidos com cadastro de clientes, produtos e pedidos, autenticação por JWT e dashboard.

| Camada   | Tecnologia                                       | Porta   |
| -------- | ------------------------------------------------ | ------- |
| Banco    | MongoDB 8 (banco `gestao_pedidos`)               | `27017` |
| Backend  | Java 21 + Spring Boot 3.5 (Maven)                | `8089`  |
| Frontend | Angular 22 + PrimeNG                             | `4200`  |

Repositório: https://github.com/vitoriadevigili/Gestao-de-pedidos

> Na Fase 1 o banco era PostgreSQL. Na Fase 2 ele foi substituído pelo MongoDB (modelo de documentos).
> O plano e as decisões da migração estão em [`docs/PLANO_MIGRACAO_MONGODB.md`](docs/PLANO_MIGRACAO_MONGODB.md).

## Pré-requisitos

Instale antes de começar:

- **JDK 21** (o Maven não precisa ser instalado: o projeto usa o Maven Wrapper `mvnw`)
- **Node.js** 22 LTS ou 24 LTS e **npm** 11 ou superior ─> https://nodejs.org/en/download
- Para o banco, conforme a opção escolhida na [seção 1](#1-banco-de-dados):
  - **Opção A (Docker):** **Docker Desktop**, com Docker Compose ─> https://www.docker.com/products/docker-desktop
  - **Opção B (dump):** **MongoDB 8** e **MongoDB Database Tools** (`mongorestore`) ─> https://www.mongodb.com/try/download/community e https://www.mongodb.com/try/download/database-tools. Se você tiver Docker, não precisa instalar nada disso: veja o passo B.2.
- Opcional: **MongoDB Compass**, para visualizar o banco ─> https://www.mongodb.com/products/tools/compass

Para conferir:

```bash
java -version
node -v
npm -v
docker compose version     # opção A
mongorestore --version     # opção B, sem Docker
```

## 1. Banco de dados

O backend espera o MongoDB em `localhost:27017`, banco `gestao_pedidos`, rodando como **replica set** `rs0`. O replica set é exigido porque a exclusão de conta usa transação, e o MongoDB só tem transações em replica set.

As coleções ficam assim:

```
gestao_pedidos
├── usuarios
├── clientes      (endereço embutido no documento)
├── produtos
└── pedidos       (itens embutidos no documento) ──> clientes, produtos
```

Existem **duas maneiras** de subir o banco já com os **mesmos dados mostrados na apresentação**. Escolha **uma**:

| | Opção A: Docker (automático) | Opção B: importar o dump |
| --- | --- | --- |
| Como funciona | O container cria o banco e carrega os dados sozinho na primeira vez que sobe | Você importa o arquivo `dump/gestao_pedidos.archive` com o `mongorestore`, como o `dump_gestao_pedidos.sql` da Fase 1 |
| Precisa de | Docker | Um MongoDB rodando como replica set (Docker, instalado na máquina ou Atlas) + `mongorestore` |
| Comandos | 1 | 2 ou 3 |

> **Git Bash no Windows:** nos comandos `docker exec` com caminhos como `/dump/...` ou `/tmp/...`, coloque `MSYS_NO_PATHCONV=1` antes do comando. Sem isso, o Git Bash converte o caminho para um caminho do Windows. No PowerShell e no CMD não é preciso.

### Opção A: Docker (automático)

O `docker-compose.yml` sobe o MongoDB 8 já como replica set. Na **primeira vez** que o container é criado, ele executa os scripts de `/docker-entrypoint-initdb.d`, que iniciam o replica set (`docker/mongo-init/01-iniciar-replica-set.js`) e carregam os dados base (`dump/seed_gestao_pedidos.js`).

**Passo a passo**

1. Na raiz do projeto, suba o banco:

   ```bash
   docker compose up -d
   ```

2. Aguarde o container ficar saudável. A coluna `STATUS` deve mostrar `(healthy)`:

   ```bash
   docker compose ps
   ```

3. Pronto: o banco já tem os dados da apresentação. Siga para o [Backend](#2-backend).

Os dados ficam no volume `mongo_data` e **não se perdem** ao parar o container (`docker compose down` ou reiniciar o computador). Os scripts de carga rodam **só quando o volume está vazio**, ou seja, o que você cadastrar no app é mantido.

**Voltar aos dados da apresentação.** Apague o volume e suba de novo. **Isso remove todos os dados do projeto:**

```bash
docker compose down -v
docker compose up -d
```

> Se o volume `mongo_data` já existia antes desta versão do projeto, os scripts de carga não rodam. Use o comando acima para recriar o volume ou importe o dump pela opção B.

### Opção B: importar o dump

O arquivo `dump/gestao_pedidos.archive` foi gerado com `mongodump` e contém o banco `gestao_pedidos` completo: os documentos e os índices. Ele é importado com o `mongorestore`. O parâmetro `--drop` apaga as coleções antes de importar, então o comando também serve para **voltar aos dados da apresentação** a qualquer momento.

**Passo a passo**

**B.1. Tenha um MongoDB rodando como replica set.** Escolha uma das formas:

- **Com Docker:** suba o container do projeto (`docker compose up -d`) e vá direto ao passo B.2.
- **MongoDB instalado na máquina:** inicie o servidor com a opção de replica set e inicie o replica set **uma única vez**:

  ```bash
  mongod --replSet rs0 --dbpath <pasta-dos-dados>
  ```

  Em outro terminal:

  ```bash
  mongosh --eval "rs.initiate({ _id: 'rs0', members: [{ _id: 0, host: 'localhost:27017' }] })"
  ```

  > Se o MongoDB foi instalado como serviço do Windows, em vez do `mongod` acima, adicione ao arquivo `mongod.cfg` (na pasta de instalação, em `bin`) o trecho `replication:` com `replSetName: rs0` na linha de baixo, indentado. Reinicie o serviço "MongoDB" e rode o `rs.initiate` acima.

- **MongoDB Atlas:** os clusters do Atlas já são replica set. Use a string de conexão do cluster nos próximos passos.

**B.2. Importe o dump.** Na raiz do projeto:

- **Com Docker** (o `mongorestore` já vem no container, e a pasta `dump/` fica disponível nele em `/dump`):

  ```bash
  docker exec gestao-pedidos-mongo mongorestore --archive=/dump/gestao_pedidos.archive --drop
  ```

- **MongoDB instalado na máquina:**

  ```bash
  mongorestore --uri="mongodb://localhost:27017/?directConnection=true" --archive=dump/gestao_pedidos.archive --drop
  ```

- **MongoDB Atlas:**

  ```bash
  mongorestore --uri="<string de conexão do Atlas>" --archive=dump/gestao_pedidos.archive --drop
  ```

O final da saída deve ser `22 document(s) restored successfully. 0 document(s) failed to restore.`

**B.3. Só para MongoDB fora do `localhost:27017` (ex.: Atlas):** informe a conexão ao backend pela variável de ambiente `MONGODB_URI`, ou num arquivo `.env` dentro de `backend/`:

```
MONGODB_URI=mongodb+srv://usuario:senha@cluster.exemplo.mongodb.net/gestao_pedidos
```

> O MongoDB Compass não importa arquivos `.archive`; use o `mongorestore`.

### Outras operações com o banco

**Gerar um novo dump** (por exemplo, para atualizar o arquivo com novos dados de demonstração):

```bash
docker exec gestao-pedidos-mongo mongodump --db=gestao_pedidos --archive=/tmp/gestao_pedidos.archive
docker cp gestao-pedidos-mongo:/tmp/gestao_pedidos.archive dump/gestao_pedidos.archive
```

Sem Docker: `mongodump --uri="mongodb://localhost:27017/?directConnection=true" --db=gestao_pedidos --archive=dump/gestao_pedidos.archive`.

**Recarregar os dados base pelo script**, sem recriar o container: `dump/seed_gestao_pedidos.js` é o mesmo script usado na opção A. Ele também documenta como os dados do PostgreSQL foram convertidos para documentos.

```bash
docker exec gestao-pedidos-mongo mongosh gestao_pedidos --quiet /dump/seed_gestao_pedidos.js
```

**Visualizar o banco.** No MongoDB Compass, conecte em `mongodb://localhost:27017/?directConnection=true`. Pelo terminal:

```bash
docker exec -it gestao-pedidos-mongo mongosh gestao_pedidos
```

## 2. Backend

Com o banco rodando:

```bash
cd backend
```

Windows (PowerShell / CMD):

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS / Git Bash:

```bash
./mvnw spring-boot:run
```

O comando compila e já inicia a API. Na primeira execução o Maven baixa as dependências, o que pode levar alguns minutos. A API está pronta quando aparecer `Started Application` no terminal e fica disponível em `http://localhost:8089`. Ao iniciar, o backend cria os índices das coleções que ainda não existirem.

## 3. Frontend

Com o backend rodando, em outro terminal:

```bash
cd frontend
npm install
npm start
```

O `npm install` baixa as dependências (só é necessário na primeira vez) e o `npm start` compila e inicia o servidor de desenvolvimento. Quando aparecer `Local: http://localhost:4200/` no terminal, acesse esse endereço no navegador.

## Acesso

Para ver os dados da apresentação, faça login com o usuário que vem nos dados base (nas duas opções de banco):

| E-mail | Senha |
| ------ | ----- |
| `teste@gmail.com` | `Teste123` |

Cada usuário vê apenas os próprios clientes, produtos e pedidos. Uma conta nova criada pela tela de cadastro começa vazia.

## Documentação

- [`docs/DIFERENCAS_POSTGRES_MONGODB.md`](docs/DIFERENCAS_POSTGRES_MONGODB.md): principais diferenças entre a versão com PostgreSQL e a com MongoDB, e roteiro do vídeo de apresentação.
- [`docs/PLANO_MIGRACAO_MONGODB.md`](docs/PLANO_MIGRACAO_MONGODB.md): plano da migração, modelagem dos documentos e decisões.
- [`docs/CONSULTAS_SQL_MONGODB.md`](docs/CONSULTAS_SQL_MONGODB.md): cada consulta da aplicação em SQL (Fase 1) e em MongoDB (Fase 2).
- [`docs/ROTEIRO_TESTES.md`](docs/ROTEIRO_TESTES.md): roteiro de testes manuais da aplicação.
- [`docs/fase1/dump_gestao_pedidos.sql`](docs/fase1/dump_gestao_pedidos.sql): dump do PostgreSQL da Fase 1 (origem dos dados base).
