import { ClientTransaction, fetchXDocument } from "x-client-transaction-id";

const document = await fetchXDocument();
const transaction = await ClientTransaction.create(document);
console.log(await transaction.generateTransactionId("GET", "/1.1/account/settings.json"));
