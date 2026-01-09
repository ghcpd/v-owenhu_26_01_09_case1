package com.example.orderservice.service;

import com.example.orderservice.model.Order;
import com.example.orderservice.model.OrderRequest;
import com.example.orderservice.model.User;
import com.example.orderservice.repository.OrderRepository;
import com.example.orderservice.repository.UserRepository;
import com.example.orderservice.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderService {
    
    private static final Logger logger = LoggerFactory.getLogger(OrderService.class);
    
    private final Map<String, Long> localSeq = new HashMap<>();
    
    @Autowired
    private OrderRepository orderRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    @Autowired
    private RestTemplate restTemplate;
    
    @Value("${external.mail.service.url}")
    private String mailServiceUrl;
    
    @Transactional
    public Order createOrder(OrderRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        Order order = new Order();
        order.setOrderId(generateOrderId());
        order.setUserId(request.getUserId());
        order.setProductName(request.getProductName());
        order.setQuantity(request.getQuantity());
        order.setTotalAmount(request.getTotalAmount());
        order.setStatus("PENDING");
        order.setMetadata(request.getMetadata());
        
        Order savedOrder = orderRepository.save(order);
        
        sendOrderConfirmationEmail(user, savedOrder);
        
        publishOrderEvent(savedOrder);
        
        logger.info("Order created successfully: {}", savedOrder.getOrderId());
        
        return savedOrder;
    }
    
    private synchronized String generateOrderId() {
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Long sequence = localSeq.getOrDefault(date, 0L);
        sequence++;
        localSeq.put(date, sequence);
        return String.format("ORD-%s-%06d", date, sequence);
    }
    
    private void sendOrderConfirmationEmail(User user, Order order) {
        Map<String, Object> emailRequest = new HashMap<>();
        emailRequest.put("to", user.getEmail());
        emailRequest.put("subject", "Order Confirmation");
        emailRequest.put("body", "Your order " + order.getOrderId() + " has been received.");
        
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(emailRequest, headers);
        
        restTemplate.postForEntity(mailServiceUrl, entity, String.class);
    }
    
    private void publishOrderEvent(Order order) {
        Map<String, Object> event = new HashMap<>();
        event.put("orderId", order.getOrderId());
        event.put("userId", order.getUserId());
        event.put("status", order.getStatus());
        event.put("timestamp", LocalDateTime.now().toString());
        
        rabbitTemplate.convertAndSend(RabbitMQConfig.ORDER_QUEUE, event);
    }
    
    @Transactional
    public Order updateOrderStatus(String orderId, String newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found"));
        
        order.setStatus(newStatus);
        Order updatedOrder = orderRepository.save(order);
        
        publishOrderEvent(updatedOrder);
        
        logger.info("Order status updated: {} -> {}", orderId, newStatus);
        
        return updatedOrder;
    }
    
    public Order getOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found"));
    }
    
    public List<Order> getOrdersByUser(Long userId) {
        return orderRepository.findByUserId(userId);
    }
    
    public List<Order> getOrdersByStatus(String status) {
        return orderRepository.findByStatus(status);
    }
    
    public List<Order> getOrdersByCategory(String category) {
        return orderRepository.findByMetadataCategory(category);
    }
}
