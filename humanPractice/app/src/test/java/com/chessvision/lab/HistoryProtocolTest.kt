package com.chessvision.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HistoryProtocolTest {
    private val owner = "11111111-1111-4111-8111-111111111111"
    private val other = "22222222-2222-4222-8222-222222222222"
    private val gameId = "33333333-3333-4333-8333-333333333333"
    private data class Req(val path: String, val headers: Map<String,String>, val body: String)
    private fun auth(id:String=owner, anonymous:Boolean=false) = """{"user":{"id":"$id","is_anonymous":$anonymous},"access_token":"access","refresh_token":"refresh","expires_in":3600}"""

    @Test fun sessionUsesOnlyPublishableKeyAndValidatedOwner() {
        val sent=mutableListOf<Req>()
        val c=HistoryProtocol("sb_publishable_test",HistoryTransport { p,h,b ->
            sent+=Req(p,h,b); HistoryResponse(200,auth())
        },{100L})
        val s=c.signIn("person@example.com","secret")
        assertEquals(owner,s.owner)
        assertEquals(3700L,s.expiresAt)
        assertEquals(HistoryProtocol.PASSWORD,sent.single().path)
        assertEquals("sb_publishable_test",sent.single().headers["apikey"])
        assertFalse(sent.single().headers.containsKey("Authorization"))
        assertEquals("secret",JSONObject(sent.single().body).getString("password"))
        c.refresh(s)
        assertEquals("refresh",JSONObject(sent.last().body).getString("refresh_token"))
        assertThrows(IllegalArgumentException::class.java) { HistoryProtocol("sb_secret_Bad") }
        assertThrows(IllegalStateException::class.java) {
            HistoryProtocol("sb_publishable_test",HistoryTransport { _,_,_ -> HistoryResponse(200,auth(anonymous=true)) })
                .signIn("person@example.com","secret")
        }
    }
    @Test fun ownerBoundUploadSendsNoOwnerOrAdministrativeMetadataAndRetriesIdempotently() {
        val history=PracticeGameDraft(id=gameId,color="white")
        history.record("e2e4","start","human")
        val game=checkNotNull(history.finish("1-0","resignation"))
        val body=HistoryProtocol.payload(game,"practice-engine/v1")
        val sent=mutableListOf<Req>()
        val c=HistoryProtocol("sb_publishable_test",HistoryTransport { p,h,b ->
            sent+=Req(p,h,b); HistoryResponse(201,"")
        })
        val s=HistorySession(owner,"access","refresh",4000)
        assertThrows(IllegalStateException::class.java) { c.upload(s,other,body) }
        assertTrue(sent.isEmpty())
        c.upload(s,owner,body)
        c.upload(s,owner,body)
        assertEquals(sent[0],sent[1])
        val req=sent.singleOrNull() ?: sent.first()
        assertEquals("/rest/v1/practice_games?on_conflict=owner_id%2Cgame_id",req.path)
        assertEquals("Bearer access",req.headers["Authorization"])
        assertEquals("resolution=ignore-duplicates,return=minimal",req.headers["Prefer"])
        val j=JSONObject(req.body)
        assertFalse(j.has("owner_id"))
        assertFalse(j.has("saved_at"))
        assertEquals(gameId,j.getString("game_id"))
        assertEquals("start",j.getJSONArray("moves").getJSONObject(0).getString("position"))
    }
    @Test fun explicitSignupDoesNotPretendToHaveSessionWhenConfirmationRequired() {
        val sent=mutableListOf<String>()
        val c=HistoryProtocol("sb_publishable_test",HistoryTransport { p,_,_ ->
            sent+=p;HistoryResponse(200,"""{"id":"$owner"}""")
        })
        assertTrue(sent.isEmpty())
        assertNull(c.signUp("person@example.com","secret"))
        assertEquals(listOf(HistoryProtocol.SIGNUP),sent)
    }
    @Test fun refreshCannotChangeAccountsAndErrorsDoNotExposeResponseBody() {
        val s=HistorySession(owner,"access","refresh",4000)
        val c=HistoryProtocol("sb_publishable_test",HistoryTransport { _,_,_ -> HistoryResponse(200,auth(other)) })
        assertThrows(IllegalStateException::class.java) { c.refresh(s) }
        val failing=HistoryProtocol("sb_publishable_test",HistoryTransport { _,_,_ -> HistoryResponse(403,"confidential") })
        val e=assertThrows(HistoryRequestFailure::class.java) { failing.upload(s,owner,"{}") }
        assertEquals(403,e.status)
        assertFalse(e.message.orEmpty().contains("confidential"))
    }
}
