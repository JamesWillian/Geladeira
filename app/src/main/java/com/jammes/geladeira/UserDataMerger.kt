package com.jammes.geladeira

/**
 * Responsável por migrar/mesclar dados criados no modo anônimo (anonUid)
 * para o usuário definitivo (targetUid).
 *
 * - Usado no fluxo de LOGIN (sign-in).
 * - No fluxo de CADASTRO (link) não precisa, pois o UID é o mesmo.
 */
fun interface UserDataMerger {
    suspend fun mergeAnonIntoUser(anonUid: String, targetUid: String)
}

/**
 * Implementação padrão: não faz nada.
 * Troque por uma implementação real quando integrar sua base (Room/Firestore/etc).
 */
object NoOpUserDataMerger : UserDataMerger {
    override suspend fun mergeAnonIntoUser(anonUid: String, targetUid: String) = Unit
}

/*
EXEMPLO (Firestore - coleção global com ownerUid):
--------------------------------------------------
Requer dependency: com.google.firebase:firebase-firestore-ktx

class FirestoreOwnerUidMerger(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val collections: List<String> = listOf("items", "lists", "events")
) : UserDataMerger {

    override suspend fun mergeAnonIntoUser(anonUid: String, targetUid: String) {
        for (col in collections) {
            val snap = db.collection(col)
                .whereEqualTo("ownerUid", anonUid)
                .get()
                .await()

            val batch = db.batch()
            snap.documents.forEach { doc ->
                batch.update(doc.reference, mapOf("ownerUid" to targetUid))
            }
            batch.commit().await()
        }
    }
}

EXEMPLO (Firestore - subcoleções /users/{uid}/...):
--------------------------------------------------
- Leia docs em /users/{anonUid}/lists, copie para /users/{targetUid}/lists e delete as antigas.
- Ou mude a modelagem para ter ownerUid global (muito mais fácil de migrar).
*/