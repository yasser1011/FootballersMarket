package com.yasser.footballersmarket.rapidapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.yasser.footballersmarket.rapidapi.dto.PlayerResponse;

import java.util.List;
import java.util.Map;

public class PlayersApiResponse {
    private List<PlayerResponse> response;
    private Integer totalNoOfPages;
    private Integer currentPage;
    @JsonProperty("errors")
    private JsonNode errors;

    public PlayersApiResponse(){}

    public PlayersApiResponse(List<PlayerResponse> response) {
        this.response = response;
    }

    public PlayersApiResponse(List<PlayerResponse> response, Integer totalNoOfPages) {
        this.response = response;
        this.totalNoOfPages = totalNoOfPages;
    }

    @JsonProperty("paging")
    private void getPages(Map<String, Object> pagingObj) {
        this.totalNoOfPages = (Integer) pagingObj.get("total");
        this.currentPage = (Integer) pagingObj.get("current");
    }

    public Integer getCurrentPage() {
        return currentPage;
    }

    public List<PlayerResponse> getResponse() {
        return response;
    }

    public void setResponse(List<PlayerResponse> response) {
        this.response = response;
    }

    public Integer getTotalNoOfPages() {
        return totalNoOfPages;
    }

    public JsonNode getErrors() {
        return errors;
    }

    // a rejected request still comes back 200, with an empty array or an object of messages here
    public boolean hasErrors() {
        return errors != null && errors.size() > 0;
    }
}
