// A imagem oficial não remove o --replSet na fase de init; sem iniciar o replica set aqui, o seed falha com "not primary".
try {
  rs.status();
} catch (e) {
  rs.initiate({ _id: "rs0", members: [{ _id: 0, host: "localhost:27017" }] });
}

while (!db.hello().isWritablePrimary) {
  sleep(200);
}

print("Replica set rs0 iniciado");
