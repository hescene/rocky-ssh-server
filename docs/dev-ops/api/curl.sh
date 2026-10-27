# deepseek api
curl https://api.deepseek.com/chat/completions -H "Content-Type: application/json" -H "Authorization: Bearer ${DEEPSEEK_API_KEY:?required}" -d '{
  "model": "deepseek-flash",
  "messages": [
    {
      "role": "user",
      "content": "1+1等于几？"
    }
  ]
}'

# openai api
curl https://totokens.cc/chat/completions -H "Content-Type: application/json" -H "Authorization: Bearer ${TOTOKENS_API_KEY:?required}" -d '{
  "model": "gpt-6-astra",
  "messages": [
    {
      "role": "user ",
      "content": "你是什么模型？"
    }
  ]
}'